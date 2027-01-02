using System.Security.Claims;
using System.Threading.RateLimiting;
using Microsoft.AspNetCore.Authentication.BearerToken;
using Microsoft.AspNetCore.DataProtection;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using KuskaGo.Accounts;

var builder = WebApplication.CreateBuilder(args);
var testing = builder.Environment.IsEnvironment("Testing");
builder.WebHost.ConfigureKestrel(options => options.Limits.MaxRequestBodySize = 16_384);
builder.Services.AddProblemDetails();
builder.Services.AddAuthorization();
builder.Services.AddAntiforgery(options => {
    options.Cookie.Name = "__Host-KuskaGo-Recovery";
    options.Cookie.SecurePolicy = CookieSecurePolicy.Always;
    options.Cookie.HttpOnly = true;
    options.Cookie.SameSite = SameSiteMode.Strict;
});
builder.Services.Configure<Microsoft.AspNetCore.Http.Features.FormOptions>(options => {
    options.MultipartBodyLengthLimit = BackupEndpoints.MaxTotalBytes + 3 * 1024 * 1024;
    options.ValueLengthLimit = 2 * 1024 * 1024;
    options.ValueCountLimit = 8;
});
var publicUrl = builder.Configuration["Accounts:PublicBaseUrl"] ?? "";
if (!Uri.TryCreate(publicUrl, UriKind.Absolute, out var publicUri) ||
    publicUri.Scheme != "https" || publicUri.AbsolutePath != "/" ||
    !string.IsNullOrEmpty(publicUri.Query) || !string.IsNullOrEmpty(publicUri.UserInfo))
    throw new InvalidOperationException("Configura Accounts:PublicBaseUrl con el origen HTTPS del servicio.");

var keys = builder.Configuration["Accounts:KeyDirectory"];
if (!testing && string.IsNullOrWhiteSpace(keys))
    throw new InvalidOperationException("Configura un directorio privado y persistente para las claves de Data Protection.");
var protection = builder.Services.AddDataProtection().SetApplicationName("pe.kuskago.accounts.v1");
if (!string.IsNullOrWhiteSpace(keys)) {
    Directory.CreateDirectory(keys);
    protection.PersistKeysToFileSystem(new DirectoryInfo(keys));
}

AccountDatabase.Register(builder.Services, builder.Configuration, testing);
builder.Services.AddIdentityApiEndpoints<IdentityUser>(options => {
    options.User.RequireUniqueEmail = true;
    options.SignIn.RequireConfirmedEmail = true;
    options.Password.RequiredLength = 8;
    options.Password.RequireDigit = true;
    options.Password.RequireUppercase = false;
    options.Password.RequireLowercase = true;
    options.Password.RequireNonAlphanumeric = false;
    options.Lockout.MaxFailedAccessAttempts = 5;
    options.Lockout.DefaultLockoutTimeSpan = TimeSpan.FromMinutes(15);
}).AddEntityFrameworkStores<AccountDb>();
builder.Services.Configure<DataProtectionTokenProviderOptions>(options => options.TokenLifespan = TimeSpan.FromMinutes(30));
builder.Services.Configure<BearerTokenOptions>(IdentityConstants.BearerScheme, options => {
    options.BearerTokenExpiration = TimeSpan.FromMinutes(10);
    options.RefreshTokenExpiration = TimeSpan.FromDays(1);
});
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.Configure<MailSettings>(builder.Configuration.GetSection("Mail"));
builder.Services.AddHttpClient("brevo", client => {
    client.BaseAddress = new Uri("https://api.brevo.com/");
    client.Timeout = TimeSpan.FromSeconds(15);
}).ConfigurePrimaryHttpMessageHandler(() => new HttpClientHandler { AllowAutoRedirect = false });
builder.Services.AddScoped<IEmailSender<IdentityUser>, BrevoEmailSender>();
if (!testing) MailSettings.Validate(builder.Configuration.GetSection("Mail").Get<MailSettings>() ?? new());

builder.Services.AddRateLimiter(options => {
    options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    options.GlobalLimiter = PartitionedRateLimiter.Create<HttpContext, string>(context =>
        RateLimitPartition.GetFixedWindowLimiter(context.Connection.RemoteIpAddress?.ToString() ?? "unknown",
            _ => new FixedWindowRateLimiterOptions { PermitLimit = 60, Window = TimeSpan.FromMinutes(1), QueueLimit = 0 }));
    options.AddPolicy("identity", context => RateLimitPartition.GetFixedWindowLimiter(
        context.Connection.RemoteIpAddress?.ToString() ?? "unknown", _ => new FixedWindowRateLimiterOptions {
            PermitLimit = 10, Window = TimeSpan.FromMinutes(1), QueueLimit = 0
        }));
    options.AddPolicy("backup-write", context => RateLimitPartition.GetFixedWindowLimiter(
        context.User.FindFirstValue(ClaimTypes.NameIdentifier) ?? "anonymous", _ => new FixedWindowRateLimiterOptions {
            PermitLimit = 10, Window = TimeSpan.FromMinutes(1), QueueLimit = 0
        }));
});

var app = builder.Build();
app.UseExceptionHandler(handler => handler.Run(async context => {
    var error = context.Features.Get<Microsoft.AspNetCore.Diagnostics.IExceptionHandlerFeature>()?.Error;
    var code = error switch {
        MailQuotaExceededException => "MAIL_DAILY_LIMIT",
        MailDeliveryException => "MAIL_DELIVERY_UNAVAILABLE",
        _ => "SERVICE_UNAVAILABLE"
    };
    context.RequestServices.GetRequiredService<ILoggerFactory>().CreateLogger("KuskaGo.Accounts")
        .LogWarning("AccountRequestFailed code {FailureCode} trace {TraceId}", code, context.TraceIdentifier);
    if (error is MailQuotaExceededException quota) {
        context.Response.StatusCode = StatusCodes.Status429TooManyRequests;
        context.Response.Headers["Retry-After"] = quota.RetryAfterSeconds.ToString(System.Globalization.CultureInfo.InvariantCulture);
        await context.Response.WriteAsJsonAsync(new { code, retryAfterSeconds = quota.RetryAfterSeconds, message = "Se alcanzo el limite diario de correo. No se envio otro mensaje." });
    } else {
        context.Response.StatusCode = StatusCodes.Status503ServiceUnavailable;
        await context.Response.WriteAsJsonAsync(new { code, message = "No se pudo enviar o completar la solicitud. Intentalo mas tarde." });
    }
}));

app.Use(async (context, next) => {
    context.Response.Headers.CacheControl = "no-store";
    context.Response.Headers["Referrer-Policy"] = "no-referrer";
    context.Response.Headers["X-Content-Type-Options"] = "nosniff";
    context.Response.Headers["X-Frame-Options"] = "DENY";
    context.Response.Headers["Content-Security-Policy"] = "default-src 'none'; style-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'";
    // Email changes and optional 2FA need dedicated UI/migration flows before exposure.
    if (context.Request.Path.StartsWithSegments("/identity/manage", StringComparison.OrdinalIgnoreCase)) {
        context.Response.StatusCode = StatusCodes.Status404NotFound;
        return;
    }
    await next();
});
if (!testing) { app.UseHsts(); app.UseHttpsRedirection(); }
app.UseAuthentication();
app.UseRateLimiter();
app.UseAuthorization();
app.UseAntiforgery();
app.MapGroup("/identity").RequireRateLimiting("identity").MapIdentityApi<IdentityUser>();
app.MapGet("/health", () => Results.Ok(new { status = "running", smsEnabled = false }));
app.MapGet("/account/me", async (HttpContext context, UserManager<IdentityUser> users) => {
    var user = await users.GetUserAsync(context.User);
    return user is { EmailConfirmed: true }
        ? Results.Ok(new { uid = user.Id, email = user.Email, verified = true, issuer = publicUri.GetLeftPart(UriPartial.Authority) })
        : Results.Unauthorized();
}).RequireAuthorization();
app.MapPost("/account/delete", async (DeleteRequest request, HttpContext context, UserManager<IdentityUser> users) => {
    var user = await users.GetUserAsync(context.User);
    if (user is null || string.IsNullOrWhiteSpace(request.Password) || request.Password.Length > 256 || !await users.CheckPasswordAsync(user, request.Password))
        return Results.Unauthorized();
    var result = await users.DeleteAsync(user);
    return result.Succeeded ? Results.Ok() : Results.Problem(statusCode: 503);
}).RequireAuthorization().RequireRateLimiting("identity");
app.MapPost("/recovery/sms", () => Results.Json(new { message = "SMS no habilitado. Usa el correo verificado." }, statusCode: 501));
RecoveryPages.Map(app);
BackupEndpoints.Map(app);
app.Run();

public record DeleteRequest(string Password);
public partial class Program { }
