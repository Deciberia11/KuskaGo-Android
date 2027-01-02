using System.Collections.Concurrent;
using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.DataProtection;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.WebUtilities;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Logging;
using KuskaGo.Accounts;
using Npgsql;
using Xunit;

public record CapturedMail(string Kind, string Email, string Value);

// Present only in the test assembly; no endpoint exposes test mail or reset codes.
public class TestEmailSender : IEmailSender<IdentityUser>
{
    public ConcurrentQueue<CapturedMail> Messages { get; } = new();
    public Task SendConfirmationLinkAsync(IdentityUser user, string email, string confirmationLink) {
        Messages.Enqueue(new("confirm", email, WebUtility.HtmlDecode(confirmationLink))); return Task.CompletedTask;
    }
    public Task SendPasswordResetCodeAsync(IdentityUser user, string email, string resetCode) {
        Messages.Enqueue(new("reset", email, resetCode)); return Task.CompletedTask;
    }
    public Task SendPasswordResetLinkAsync(IdentityUser user, string email, string resetLink)
        => throw new NotSupportedException();
}

public class AccountsFactory : WebApplicationFactory<Program>
{
    private readonly string directory = Path.Combine(Path.GetTempPath(), "KuskaGo.Accounts.Tests-" + Guid.NewGuid().ToString("N"));
    private readonly string? postgresConnection = TestPostgresConnection();
    private bool databaseReady;
    private static string? TestPostgresConnection()
    {
        var value = Environment.GetEnvironmentVariable("KUSKAGO_TEST_POSTGRES");
        if (string.IsNullOrWhiteSpace(value)) return null;
        var options = new NpgsqlConnectionStringBuilder(value);
        if (options.Host != "127.0.0.1" || options.Port == 5432 || options.Username != "kuska_test_admin" || options.Database != "postgres")
            throw new InvalidOperationException("Las pruebas PostgreSQL solo admiten el clúster local aislado del script de pruebas.");
        options.Database = "kuskago_test_" + Guid.NewGuid().ToString("N");
        return options.ConnectionString;
    }
    public TestEmailSender Mail { get; } = new();
    protected override void ConfigureWebHost(IWebHostBuilder builder)
    {
        Directory.CreateDirectory(directory);
        builder.UseEnvironment("Testing");
        builder.ConfigureLogging(logging => logging.AddConsole().SetMinimumLevel(LogLevel.Debug));
        builder.ConfigureAppConfiguration((_, config) => config.AddInMemoryCollection(new Dictionary<string, string?> {
            ["Accounts:PublicBaseUrl"] = "https://localhost/",
            ["Accounts:KeyDirectory"] = Path.Combine(directory, "keys"),
            ["ConnectionStrings:Accounts"] = "Data Source=" + Path.Combine(directory, "test.db"),
            ["AllowedHosts"] = "localhost"
            ,["Logging:LogLevel:Microsoft.AspNetCore.Diagnostics.ExceptionHandlerMiddleware"] = "Error"
        }));
        builder.ConfigureServices(services => {
            services.RemoveAll<DbContextOptions<AccountDb>>();
            if (postgresConnection is null) {
                services.AddDbContext<AccountDb>(options => options.UseSqlite("Data Source=" + Path.Combine(directory, "test.db")));
            } else {
                services.RemoveAll<AccountDb>();
                services.AddDbContext<PostgresAccountDb>(options => options.UseNpgsql(postgresConnection, pg => pg.SetPostgresVersion(17, 0)));
                services.AddScoped<AccountDb>(sp => sp.GetRequiredService<PostgresAccountDb>());
            }
            services.AddDataProtection().PersistKeysToFileSystem(new DirectoryInfo(Path.Combine(directory, "keys")));
            services.RemoveAll<IEmailSender<IdentityUser>>();
            services.AddSingleton<IEmailSender<IdentityUser>>(Mail);
        });
    }
    public async Task<HttpClient> ReadyClient()
    {
        var client = CreateClient(new WebApplicationFactoryClientOptions { BaseAddress = new Uri("https://localhost"), AllowAutoRedirect = false });
        using var scope = Services.CreateScope();
        var database = scope.ServiceProvider.GetRequiredService<AccountDb>().Database;
        if (postgresConnection is null) await database.EnsureCreatedAsync();
        else await database.MigrateAsync();
        databaseReady = true;
        return client;
    }
    protected override void Dispose(bool disposing)
    {
        base.Dispose(disposing);
        if (disposing && databaseReady && postgresConnection is not null) {
            // Only the randomly named database in the isolated local test cluster is disposable.
            using var cleanup = new PostgresAccountDb(new DbContextOptionsBuilder<PostgresAccountDb>()
                .UseNpgsql(postgresConnection, pg => pg.SetPostgresVersion(17, 0)).Options);
            cleanup.Database.EnsureDeleted();
        }
        var resolved = Path.GetFullPath(directory);
        if (disposing && resolved.StartsWith(Path.GetFullPath(Path.GetTempPath()), StringComparison.OrdinalIgnoreCase)
            && Path.GetFileName(resolved).StartsWith("KuskaGo.Accounts.Tests-", StringComparison.Ordinal)
            && Directory.Exists(resolved)) {
            try { Directory.Delete(resolved, true); } catch (IOException) { }
        }
    }
}

public class AccountsTests
{
    private const string Email = "persona@example.test";
    private const string Password = "ClaveLocal123";
    private static async Task RegisterAndConfirm(AccountsFactory factory, HttpClient client)
    {
        var registration = await client.PostAsJsonAsync("/identity/register", new { email = Email, password = Password });
        Assert.Equal(HttpStatusCode.OK, registration.StatusCode);
        var link = factory.Mail.Messages.Single(m => m.Kind == "confirm").Value;
        var query = new Uri(link).Query;
        var confirmation = await client.GetAsync("/verify-email" + query);
        Assert.Equal(HttpStatusCode.OK, confirmation.StatusCode);
    }

    [Fact]
    public async Task UnverifiedEmailCannotLogIn()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        await client.PostAsJsonAsync("/identity/register", new { email = Email, password = Password });
        var login = await client.PostAsJsonAsync("/identity/login", new { email = Email, password = Password });
        Assert.Equal(HttpStatusCode.Unauthorized, login.StatusCode);
        Assert.Single(factory.Mail.Messages);
    }

    [Fact]
    public async Task VerifiedUserGetsOwnUidAndCannotReadWithoutToken()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        Assert.Equal(HttpStatusCode.Unauthorized, (await client.GetAsync("/account/me")).StatusCode);
        await RegisterAndConfirm(factory, client);
        var login = await client.PostAsJsonAsync("/identity/login", new { email = Email, password = Password });
        var body = await login.Content.ReadFromJsonAsync<JsonElement>();
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", body.GetProperty("accessToken").GetString());
        var profile = await client.GetFromJsonAsync<JsonElement>("/account/me");
        Assert.Equal(Email, profile.GetProperty("email").GetString());
        Assert.True(profile.GetProperty("verified").GetBoolean());
        Assert.Equal("https://localhost", profile.GetProperty("issuer").GetString());
        Assert.False(string.IsNullOrWhiteSpace(profile.GetProperty("uid").GetString()));
    }

    [Fact]
    public async Task ResetCodeIsSingleUseAndOldPasswordStopsWorking()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        await RegisterAndConfirm(factory, client);
        Assert.Equal(HttpStatusCode.OK, (await client.PostAsJsonAsync("/identity/forgotPassword", new { email = Email })).StatusCode);
        var code = factory.Mail.Messages.Single(m => m.Kind == "reset").Value;
        var reset = new { email = Email, resetCode = code, newPassword = "NuevaClave456" };
        Assert.Equal(HttpStatusCode.OK, (await client.PostAsJsonAsync("/identity/resetPassword", reset)).StatusCode);
        Assert.Equal(HttpStatusCode.BadRequest, (await client.PostAsJsonAsync("/identity/resetPassword", reset)).StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, (await client.PostAsJsonAsync("/identity/login", new { email = Email, password = Password })).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await client.PostAsJsonAsync("/identity/login", new { email = Email, password = "NuevaClave456" })).StatusCode);
    }

    [Fact]
    public async Task UnknownEmailHasGenericResponseAndSendsNothing()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        var response = await client.PostAsJsonAsync("/identity/forgotPassword", new { email = "noexiste@example.test" });
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        Assert.Empty(factory.Mail.Messages);
    }

    [Fact]
    public async Task RecoveryFormRequiresAntiforgeryAndDoesNotLeakToOtherOrigins()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        var result = await client.PostAsync("/recover", new FormUrlEncodedContent(new Dictionary<string,string> {
            ["userId"] = "nobody", ["code"] = "invalid", ["password"] = "ClaveFicticia123", ["confirmation"] = "ClaveFicticia123"
        }));
        Assert.Equal(HttpStatusCode.BadRequest, result.StatusCode);
        Assert.Equal("no-store", result.Headers.CacheControl!.ToString());
        Assert.Equal("no-referrer", result.Headers.GetValues("Referrer-Policy").Single());
    }

    [Fact]
    public async Task RecoveryPageCanResetWithItsOwnAntiforgeryToken()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        await RegisterAndConfirm(factory, client);
        await client.PostAsJsonAsync("/identity/forgotPassword", new { email = Email });
        var code = factory.Mail.Messages.Single(m => m.Kind == "reset").Value;
        string uid;
        using (var scope = factory.Services.CreateScope()) {
            uid = (await scope.ServiceProvider.GetRequiredService<UserManager<IdentityUser>>().FindByEmailAsync(Email))!.Id;
        }
        var path = QueryHelpers.AddQueryString("/recover", new Dictionary<string,string?> { ["userId"] = uid, ["code"] = code });
        var page = await client.GetAsync(path);
        Assert.Equal(HttpStatusCode.OK, page.StatusCode);
        var html = await page.Content.ReadAsStringAsync();
        var token = WebUtility.HtmlDecode(Regex.Match(html, "name='__RequestVerificationToken' value='([^']+)'" ).Groups[1].Value);
        Assert.False(string.IsNullOrWhiteSpace(token));
        var changed = await client.PostAsync("/recover", new FormUrlEncodedContent(new Dictionary<string,string> {
            ["__RequestVerificationToken"] = token, ["userId"] = uid, ["code"] = code,
            ["password"] = "NuevaClave789", ["confirmation"] = "NuevaClave789"
        }));
        Assert.Equal(HttpStatusCode.OK, changed.StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await client.PostAsJsonAsync("/identity/login", new { email = Email, password = "NuevaClave789" })).StatusCode);
    }

    [Fact]
    public async Task SmsIsExplicitlyUnavailable()
    {
        using var factory = new AccountsFactory(); using var client = await factory.ReadyClient();
        Assert.Equal(HttpStatusCode.NotImplemented, (await client.PostAsJsonAsync("/recovery/sms", new { })).StatusCode);
        Assert.Empty(factory.Mail.Messages);
    }
}

public class RecoveryPresentationTests
{
    [Fact]
    public async Task RecoveryPageLoadsOnlyItsOwnStylesAndShowsPasswordRequirements()
    {
        using var factory = new AccountsFactory();
        using var client = await factory.ReadyClient();
        var page = await client.GetAsync("/recover?userId=synthetic&code=synthetic");
        Assert.Equal(HttpStatusCode.OK, page.StatusCode);
        Assert.Contains("style-src 'self'", page.Headers.GetValues("Content-Security-Policy").Single());
        var html = await page.Content.ReadAsStringAsync();
        Assert.Contains("/account-style.css", html);
        Assert.Contains("aria-describedby='rules'", html);
        Assert.Contains("minlength='8'", html);
        Assert.DoesNotContain("<script", html);
        var css = await client.GetAsync("/account-style.css");
        Assert.Equal(HttpStatusCode.OK, css.StatusCode);
        Assert.Equal("text/css", css.Content.Headers.ContentType?.MediaType);
    }

    [Fact]
    public async Task MismatchedPasswordsReturnAnAccessibleFormWithoutEchoingPasswords()
    {
        using var factory = new AccountsFactory();
        using var client = await factory.ReadyClient();
        var html = await client.GetStringAsync("/recover?userId=synthetic&code=synthetic");
        var token = WebUtility.HtmlDecode(Regex.Match(html, "name='__RequestVerificationToken' value='([^']+)'").Groups[1].Value);
        var result = await client.PostAsync("/recover", new FormUrlEncodedContent(new Dictionary<string,string> {
            ["__RequestVerificationToken"] = token, ["userId"] = "synthetic", ["code"] = "synthetic",
            ["password"] = "SyntheticOnly123", ["confirmation"] = "DifferentOnly456"
        }));
        Assert.Equal(HttpStatusCode.BadRequest, result.StatusCode);
        var body = await result.Content.ReadAsStringAsync();
        Assert.Contains("role='alert'", body);
        Assert.Contains("name='__RequestVerificationToken'", body);
        Assert.DoesNotContain("SyntheticOnly123", body);
        Assert.DoesNotContain("DifferentOnly456", body);
    }
}
