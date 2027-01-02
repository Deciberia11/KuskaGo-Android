using System.Net;
using System.Text.Encodings.Web;
using System.Text.Json;
using Microsoft.AspNetCore.Identity;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Options;
using KuskaGo.Accounts;
using Xunit;

public class BrevoTests
{
    private class Capture : HttpMessageHandler, IHttpClientFactory
    {
        public string Body = "";
        public int Count;
        public HttpClient CreateClient(string name) => new(this, false) { BaseAddress = new Uri("https://api.brevo.com/") };
        protected override async Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken token)
        {
            Assert.Equal("https://api.brevo.com/v3/smtp/email", request.RequestUri!.AbsoluteUri);
            Assert.Equal("test-key-not-a-real-credential", request.Headers.GetValues("api-key").Single());
            Body = await request.Content!.ReadAsStringAsync(token); Count++;
            return new HttpResponseMessage(HttpStatusCode.Created);
        }
    }

    [Fact]
    public async Task EncodedIdentityLinkUsesTrustedOriginAndQuotaPreventsExtraSend()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        using var scope = factory.Services.CreateScope();
        var capture = new Capture();
        var config = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string,string?> {
            ["Accounts:PublicBaseUrl"] = "https://accounts.example.test/"
        }).Build();
        var sender = new BrevoEmailSender(capture, Options.Create(new MailSettings {
            ApiKey = "test-key-not-a-real-credential", SenderEmail = "sender@example.test", DailyLimit = 1, DailyRecipientLimit = 1
        }), config, scope.ServiceProvider.GetRequiredService<AccountDb>(), TimeProvider.System);
        var user = new IdentityUser { Id = "test-user" };
        await sender.SendConfirmationLinkAsync(user, "recipient@example.test",
            HtmlEncoder.Default.Encode("https://untrusted.example.test/identity/confirmEmail?userId=test-user&code=example-code"));
        var html = JsonDocument.Parse(capture.Body).RootElement.GetProperty("htmlContent").GetString()!;
        Assert.Contains("https://accounts.example.test/verify-email?userId=test-user&amp;code=example-code", html);
        Assert.DoesNotContain("untrusted", html);
        Assert.DoesNotContain("amp;amp", html);
        var quota = await Assert.ThrowsAsync<MailQuotaExceededException>(() => sender.SendPasswordResetCodeAsync(user, "recipient@example.test", "another-code"));
        Assert.InRange(quota.RetryAfterSeconds, 1, 86400);
        Assert.Equal(1, capture.Count);
    }
}
