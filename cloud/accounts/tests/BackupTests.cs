using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Security.Cryptography;
using System.Text.Json;
using KuskaGo.Accounts;
using Microsoft.EntityFrameworkCore;
using Xunit;

public class BackupTests
{
    [Fact]
    public void SqlServerCompositePrimaryKeysFitTheClusteredIndexLimit()
    {
        using var db = new AccountDb(new DbContextOptionsBuilder<AccountDb>()
            .UseSqlServer("Server=localhost;Database=DesignOnly;Integrated Security=true;Encrypt=true").Options);
        foreach (var entity in db.Model.GetEntityTypes()) {
            var primary = entity.FindPrimaryKey();
            if (primary is null) continue;
            var bytes = primary.Properties.Sum(p => p.ClrType == typeof(string)
                ? 2 * (p.GetMaxLength() ?? 450) : p.ClrType == typeof(long) ? 8 : 4);
            Assert.True(bytes <= 900, entity.Name + " exceeds the SQL Server clustered primary-key limit");
        }
    }
    private static async Task Login(AccountsFactory factory, HttpClient client, string email)
    {
        const string password = "ClavePrueba123";
        Assert.Equal(HttpStatusCode.OK, (await client.PostAsJsonAsync("/identity/register", new { email, password })).StatusCode);
        var link = factory.Mail.Messages.Single(m => m.Email == email && m.Kind == "confirm").Value;
        Assert.Equal(HttpStatusCode.OK, (await client.GetAsync("/verify-email" + new Uri(link).Query)).StatusCode);
        var response = await client.PostAsJsonAsync("/identity/login", new { email, password });
        var token = (await response.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("accessToken").GetString();
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);
    }

    private static string Manifest(string? fileId = null) => JsonSerializer.Serialize(new {
        schemaVersion = 1, profile = new { dni = "12345678", name = "Persona de prueba" },
        prefs = new { }, family = Array.Empty<object>(),
        documents = fileId == null ? Array.Empty<object>() : new object[] { new { name = "Documento", fileId } },
        answers = Array.Empty<object>(), routes = Array.Empty<int>(), tramites = Array.Empty<object>()
    });

    private static async Task<HttpResponseMessage> Put(HttpClient client, long revision, string manifest, string? id = null, byte[]? data = null)
    {
        using var body = new MultipartFormDataContent();
        body.Add(new StringContent(manifest), "manifest");
        if (id != null && data != null) body.Add(new ByteArrayContent(data), id, "document.bin");
        using var request = new HttpRequestMessage(HttpMethod.Put, "/backup") { Content = body };
        request.Headers.TryAddWithoutValidation("If-Match", "\"" + revision + "\"");
        return await client.SendAsync(request);
    }

    [Fact]
    public async Task BackupRequiresAuthentication()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        Assert.Equal(HttpStatusCode.Unauthorized, (await client.GetAsync("/backup")).StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, (await Put(client, 0, Manifest())).StatusCode);
    }

    [Fact]
    public async Task MissingOrCorruptFileDoesNotCreatePartialBackup()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        await Login(factory, client, "files@example.test");
        byte[] data = [1, 2, 3];
        var id = Convert.ToHexString(SHA256.HashData(data)).ToLowerInvariant();
        Assert.Equal(HttpStatusCode.BadRequest, (await Put(client, 0, Manifest(id))).StatusCode);
        Assert.Equal(HttpStatusCode.NotFound, (await client.GetAsync("/backup")).StatusCode);
        Assert.Equal(HttpStatusCode.BadRequest, (await Put(client, 0, Manifest(id), id, [9])).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await Put(client, 0, Manifest(id), id, data)).StatusCode);
        Assert.Equal(data, await client.GetByteArrayAsync("/backup/files/1/" + id));
    }

    [Fact]
    public async Task ConflictsPreserveLatestCopyAndOtherAccountsCannotReadIt()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        await Login(factory, client, "owner@example.test");
        Assert.Equal(HttpStatusCode.OK, (await Put(client, 0, Manifest())).StatusCode);
        Assert.Equal(HttpStatusCode.PreconditionFailed, (await Put(client, 0, Manifest())).StatusCode);
        Assert.Equal(1, (await client.GetFromJsonAsync<JsonElement>("/backup")).GetProperty("revision").GetInt64());
        using var other = await factory.ReadyClient();
        await Login(factory, other, "other@example.test");
        Assert.Equal(HttpStatusCode.NotFound, (await other.GetAsync("/backup")).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await Put(other, 0, Manifest())).StatusCode);
    }

    [Fact]
    public async Task OnlyLatestAndPreviousFilesAreRetainedAndDeletionCascades()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        await Login(factory, client, "retention@example.test");
        byte[] data = [4, 5]; var id = Convert.ToHexString(SHA256.HashData(data)).ToLowerInvariant();
        for (var revision = 0; revision < 3; revision++)
            Assert.Equal(HttpStatusCode.OK, (await Put(client, revision, Manifest(id), id, data)).StatusCode);
        Assert.Equal(HttpStatusCode.NotFound, (await client.GetAsync("/backup/files/1/" + id)).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await client.GetAsync("/backup/files/2/" + id)).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await client.PostAsJsonAsync("/account/delete", new { password = "ClavePrueba123" })).StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, (await client.GetAsync("/backup")).StatusCode);
    }
}
