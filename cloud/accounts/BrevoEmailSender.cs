using System.Net.Mail;
using System.Net.Http.Json;
using System.Security.Cryptography;
using System.Text;
using System.Text.Encodings.Web;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.WebUtilities;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Options;

namespace KuskaGo.Accounts;

public sealed class MailQuotaExceededException(int retryAfterSeconds) : InvalidOperationException("Limite de correo alcanzado.")
{
    public int RetryAfterSeconds { get; } = retryAfterSeconds;
}

public sealed class MailDeliveryException : InvalidOperationException
{
    public MailDeliveryException() : base("El proveedor no acepto el envio.") { }
}

public class MailSettings
{
    public string ApiKey { get; set; } = "";
    public string SenderEmail { get; set; } = "";
    public string SenderName { get; set; } = "KuskaGo";
    public int DailyLimit { get; set; } = 50;
    public int DailyRecipientLimit { get; set; } = 6;

    public static void Validate(MailSettings settings)
    {
        if (string.IsNullOrWhiteSpace(settings.ApiKey) || !MailAddress.TryCreate(settings.SenderEmail, out _) ||
            settings.DailyLimit is < 1 or > 300 || settings.DailyRecipientLimit is < 1 or > 20)
            throw new InvalidOperationException("Configura el remitente verificado, la credencial privada de Brevo y limites de envio validos.");
    }
}

public class BrevoEmailSender(IHttpClientFactory clients, IOptions<MailSettings> settings,
    IConfiguration config, AccountDb db, TimeProvider clock) : IEmailSender<IdentityUser>
{
    public Task SendConfirmationLinkAsync(IdentityUser user, string email, string confirmationLink)
    {
        // Discard the incoming host. Email links always use the configured HTTPS origin.
        var supplied = new Uri(System.Net.WebUtility.HtmlDecode(confirmationLink));
        var origin = new Uri(config["Accounts:PublicBaseUrl"]!);
        var path = QueryHelpers.ParseQuery(supplied.Query).ContainsKey("changedEmail") ? supplied.AbsolutePath : "/verify-email";
        var trusted = new UriBuilder(origin) { Path = path, Query = supplied.Query.TrimStart('?'), Fragment = "" }.Uri;
        return Send(email, "Verifica tu correo de KuskaGo", "Verificar mi correo", trusted.AbsoluteUri);
    }

    public Task SendPasswordResetCodeAsync(IdentityUser user, string email, string resetCode)
    {
        var origin = config["Accounts:PublicBaseUrl"]!.TrimEnd('/');
        var link = QueryHelpers.AddQueryString(origin + "/recover", new Dictionary<string, string?> { ["userId"] = user.Id, ["code"] = resetCode });
        return Send(email, "Recupera tu cuenta de KuskaGo", "Elegir una contraseña nueva", link);
    }

    public Task SendPasswordResetLinkAsync(IdentityUser user, string email, string resetLink)
        => throw new NotSupportedException("Usa el flujo de codigo de Identity y la pagina /recover.");

    private async Task ReserveQuota(string email)
    {
        var day = clock.GetUtcNow().ToString("yyyyMMdd");
        var normalized = email.Trim().ToUpperInvariant();
        var recipient = Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(normalized)));
        var keys = new[] { day + ":total", day + ":" + recipient };
        await using var transaction = await db.Database.BeginTransactionAsync();
        foreach (var key in keys)
            if (!await db.MailQuotas.AnyAsync(q => q.Key == key)) db.MailQuotas.Add(new MailQuota { Key = key });
        await db.SaveChangesAsync();
        for (var i = 0; i < keys.Length; i++)
        {
            var key = keys[i];
            var max = i == 0 ? settings.Value.DailyLimit : settings.Value.DailyRecipientLimit;
            var changed = await db.MailQuotas.Where(q => q.Key == key && q.Count < max)
                .ExecuteUpdateAsync(update => update.SetProperty(q => q.Count, q => q.Count + 1));
            if (changed != 1) {
                var now = clock.GetUtcNow();
                var nextDay = new DateTimeOffset(now.UtcDateTime.Date.AddDays(1), TimeSpan.Zero);
                throw new MailQuotaExceededException(Math.Max(1, (int)Math.Ceiling((nextDay - now).TotalSeconds)));
            }
        }
        await transaction.CommitAsync();
        // Failed sends still consume a reservation, so retries cannot bypass the cap.
    }

    private async Task Send(string recipient, string subject, string action, string link)
    {
        MailSettings.Validate(settings.Value);
        await ReserveQuota(recipient);
        var html = "<!doctype html><html lang='es'><body><h1>KuskaGo</h1><p>Solicitaste una operacion de cuenta.</p><p><a href='" +
            HtmlEncoder.Default.Encode(link) + "'>" + HtmlEncoder.Default.Encode(action) +
            "</a></p><p>El enlace vence en 30 minutos. Si no lo solicitaste, ignora este correo. Nunca compartas tu contraseña.</p></body></html>";
        using var request = new HttpRequestMessage(HttpMethod.Post, "v3/smtp/email");
        request.Headers.TryAddWithoutValidation("api-key", settings.Value.ApiKey);
        request.Content = JsonContent.Create(new {
            sender = new { email = settings.Value.SenderEmail, name = settings.Value.SenderName },
            to = new[] { new { email = recipient } }, subject, htmlContent = html
        });
        using var response = await clients.CreateClient("brevo").SendAsync(request);
        if (!response.IsSuccessStatusCode) throw new MailDeliveryException();
        // Acceptance by the provider is not proof of delivery. Do not log body, links or addresses.
    }
}
