using System.Globalization;
using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.AspNetCore.Http.Features;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;

namespace KuskaGo.Accounts;

public class BackupHead { public string UserId { get; set; } = ""; public long Revision { get; set; } }
public class BackupSnapshot {
    public string UserId { get; set; } = ""; public long Revision { get; set; }
    public string Manifest { get; set; } = ""; public string ManifestHash { get; set; } = "";
    public DateTimeOffset CreatedUtc { get; set; }
}
public class BackupAttachment {
    public string UserId { get; set; } = ""; public long Revision { get; set; }
    public string FileId { get; set; } = ""; public byte[] Content { get; set; } = [];
}

public static partial class BackupEndpoints
{
    public const long MaxFileBytes = 20 * 1024 * 1024;
    public const long MaxTotalBytes = 25 * 1024 * 1024;
    private static readonly SemaphoreSlim UploadSlots = new(2);
    [GeneratedRegex("^[0-9a-f]{64}$", RegexOptions.CultureInvariant)]
    private static partial Regex FileIdPattern();

    public static void Map(WebApplication app)
    {
        app.MapGet("/backup", async (HttpContext context, AccountDb db, UserManager<IdentityUser> users) => {
            var owner = await users.GetUserAsync(context.User);
            if (owner is not { EmailConfirmed: true }) return Results.Unauthorized();
            var head = await db.BackupHeads.AsNoTracking().SingleOrDefaultAsync(x => x.UserId == owner.Id);
            if (head is null) return Results.NotFound();
            var snapshot = await db.BackupSnapshots.AsNoTracking().SingleAsync(x => x.UserId == owner.Id && x.Revision == head.Revision);
            context.Response.Headers.ETag = '"' + snapshot.Revision.ToString(CultureInfo.InvariantCulture) + '"';
            return Results.Ok(new { revision = snapshot.Revision, createdUtc = snapshot.CreatedUtc,
                manifestHash = snapshot.ManifestHash, manifest = JsonSerializer.Deserialize<JsonElement>(snapshot.Manifest) });
        }).RequireAuthorization();

        app.MapGet("/backup/files/{revision:long}/{fileId}", async (long revision, string fileId,
            HttpContext context, AccountDb db, UserManager<IdentityUser> users) => {
            var owner = await users.GetUserAsync(context.User);
            if (owner is not { EmailConfirmed: true }) return Results.Unauthorized();
            if (!FileIdPattern().IsMatch(fileId)) return Results.BadRequest();
            var file = await db.BackupAttachments.AsNoTracking().SingleOrDefaultAsync(x =>
                x.UserId == owner.Id && x.Revision == revision && x.FileId == fileId);
            return file is null ? Results.NotFound() : Results.File(file.Content, "application/octet-stream", fileId + ".bin");
        }).RequireAuthorization();

        app.MapPut("/backup", async (HttpContext context, AccountDb db, UserManager<IdentityUser> users) => {
            var owner = await users.GetUserAsync(context.User);
            if (owner is not { EmailConfirmed: true }) return Results.Unauthorized();
            if (!TryRevision(context.Request.Headers.IfMatch.ToString(), out var expected))
                return Results.Json(new { message = "Falta la revision de la copia." }, statusCode: 428);
            if (!context.Request.HasFormContentType || !context.Request.ContentType!.StartsWith("multipart/form-data", StringComparison.OrdinalIgnoreCase))
                return Results.BadRequest();
            if (!await UploadSlots.WaitAsync(0, context.RequestAborted)) return Results.StatusCode(429);
            try {
                var size = context.Features.Get<IHttpMaxRequestBodySizeFeature>();
                if (size is { IsReadOnly: false }) size.MaxRequestBodySize = MaxTotalBytes + 3 * 1024 * 1024;
                var form = await context.Request.ReadFormAsync(context.RequestAborted);
                var manifest = form["manifest"].ToString();
                HashSet<string> required;
                try { required = ValidateManifest(manifest); }
                catch (Exception e) when (e is JsonException or FormatException or InvalidOperationException or KeyNotFoundException) {
                    return Results.BadRequest(new { message = "La copia no tiene el formato esperado." });
                }
                if (form.Files.Count > 40 || form.Files.Sum(x => x.Length) > MaxTotalBytes) return Results.StatusCode(413);
                var files = new Dictionary<string, byte[]>();
                foreach (var part in form.Files) {
                    if (part.Length > MaxFileBytes || !FileIdPattern().IsMatch(part.Name) || !required.Contains(part.Name) || files.ContainsKey(part.Name))
                        return Results.BadRequest(new { message = "Archivo inesperado o demasiado grande." });
                    await using var memory = new MemoryStream();
                    await part.CopyToAsync(memory, context.RequestAborted);
                    var bytes = memory.ToArray();
                    if (Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant() != part.Name) return Results.BadRequest(new { message = "El archivo no coincide con su huella." });
                    files.Add(part.Name, bytes);
                }
                if (!required.SetEquals(files.Keys)) return Results.BadRequest(new { message = "Faltan archivos; no se guardo una copia parcial." });
                await using var transaction = await db.Database.BeginTransactionAsync(context.RequestAborted);
                var head = await db.BackupHeads.SingleOrDefaultAsync(x => x.UserId == owner.Id, context.RequestAborted);
                if ((head?.Revision ?? 0) != expected) return Results.StatusCode(412);
                var revision = checked(expected + 1);
                if (head is null) db.BackupHeads.Add(new BackupHead { UserId = owner.Id, Revision = revision });
                else head.Revision = revision;
                var snapshot = new BackupSnapshot { UserId = owner.Id, Revision = revision, Manifest = manifest,
                    ManifestHash = Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(manifest))).ToLowerInvariant(), CreatedUtc = DateTimeOffset.UtcNow };
                db.BackupSnapshots.Add(snapshot);
                foreach (var file in files) db.BackupAttachments.Add(new BackupAttachment { UserId = owner.Id, Revision = revision, FileId = file.Key, Content = file.Value });
                // Latest and previous complete generations are retained in the same transaction.
                await db.BackupSnapshots.Where(x => x.UserId == owner.Id && x.Revision < revision - 1).ExecuteDeleteAsync(context.RequestAborted);
                try { await db.SaveChangesAsync(context.RequestAborted); }
                catch (DbUpdateConcurrencyException) { return Results.StatusCode(412); }
                catch (DbUpdateException) { return Results.Json(new { message = "No se guardo la copia. Actualiza su estado antes de reintentar." }, statusCode: 409); }
                await transaction.CommitAsync(context.RequestAborted);
                context.Response.Headers.ETag = '"' + revision.ToString(CultureInfo.InvariantCulture) + '"';
                return Results.Ok(new { revision, createdUtc = snapshot.CreatedUtc, manifestHash = snapshot.ManifestHash });
            } finally { UploadSlots.Release(); }
        }).RequireAuthorization().RequireRateLimiting("backup-write");
    }

    private static bool TryRevision(string value, out long revision)
        => long.TryParse(value.Trim('"'), NumberStyles.None, CultureInfo.InvariantCulture, out revision) && revision >= 0;

    public static HashSet<string> ValidateManifest(string text)
    {
        if (Encoding.UTF8.GetByteCount(text) > 2 * 1024 * 1024) throw new FormatException();
        using var parsed = JsonDocument.Parse(text, new JsonDocumentOptions { MaxDepth = 32 });
        var root = parsed.RootElement;
        if (root.GetProperty("schemaVersion").GetInt32() != 1) throw new FormatException();
        var allowed = new HashSet<string> { "schemaVersion", "profile", "prefs", "family", "documents", "answers", "routes", "tramites", "profilePhoto" };
        if (root.EnumerateObject().Any(x => !allowed.Contains(x.Name))) throw new FormatException();
        var dni = root.GetProperty("profile").GetProperty("dni").GetString() ?? "";
        if (!Regex.IsMatch(dni, "^[0-9]{8}$")) throw new FormatException();
        root.GetProperty("profile").GetProperty("name").GetString();
        root.GetProperty("prefs").EnumerateObject();
        foreach (var (key, max) in new[] { ("family", 200), ("documents", 200), ("answers", 1000), ("routes", 100), ("tramites", 1000) })
            if (root.GetProperty(key).GetArrayLength() > max) throw new FormatException();
        var files = new HashSet<string>();
        void Reference(JsonElement item) {
            if (!item.TryGetProperty("fileId", out var property) || property.ValueKind == JsonValueKind.Null) return;
            var id = property.GetString() ?? "";
            if (!FileIdPattern().IsMatch(id)) throw new FormatException();
            files.Add(id);
        }
        foreach (var doc in root.GetProperty("documents").EnumerateArray()) Reference(doc);
        if (root.TryGetProperty("profilePhoto", out var photo) && photo.ValueKind != JsonValueKind.Null) Reference(photo);
        if (files.Count > 40) throw new FormatException();
        return files;
    }
}
