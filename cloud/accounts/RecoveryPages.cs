using System.Text;
using System.Text.Encodings.Web;
using Microsoft.AspNetCore.Antiforgery;
using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.WebUtilities;

namespace KuskaGo.Accounts;

public static class RecoveryPages
{
    private static string E(string value) => HtmlEncoder.Default.Encode(value);
    private const string Css = """
        :root{color-scheme:light;font-family:system-ui,-apple-system,'Segoe UI',sans-serif;color:#183b32;background:#fffaf0}
        *{box-sizing:border-box}body{margin:0;padding:28px 16px;line-height:1.55}main{max-width:480px;margin:0 auto;background:#fff;border:1px solid #dbe5de;border-radius:24px;padding:28px;box-shadow:0 8px 30px #183b3210}
        .brand{color:#087b5c;font-weight:750;letter-spacing:.04em;margin:0 0 14px}h1{font-size:1.8rem;line-height:1.2;margin:0 0 18px}p{margin:12px 0}label{display:block;font-weight:650;margin:20px 0 6px}input[type=password]{display:block;width:100%;min-height:52px;padding:12px;border:1px solid #76877d;border-radius:12px;font:inherit;margin-top:8px}input:focus-visible,button:focus-visible,a:focus-visible{outline:3px solid #d9a23d;outline-offset:3px}button{width:100%;min-height:54px;border:0;border-radius:14px;background:#087b5c;color:#fff;font:inherit;font-weight:700;margin-top:24px;padding:12px;cursor:pointer}.help{font-size:.95rem;color:#52645b}.rules{background:#f1f7f3;border-radius:12px;padding:14px 18px;margin:18px 0}.rules ul{margin:8px 0;padding-left:22px}.error{background:#fff0ee;color:#8b2922;border:1px solid #c37d76;border-radius:12px;padding:12px}footer{font-size:.9rem;color:#52645b;margin-top:24px}@media(max-width:380px){main{padding:20px}h1{font-size:1.55rem}}
        """;
    private static string Page(string body) => "<!doctype html><html lang='es'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><meta name='referrer' content='no-referrer'><link rel='stylesheet' href='/account-style.css'><title>KuskaGo - Recuperar cuenta</title></head><body><main><p class='brand'>KuskaGo</p><h1>Recupera tu cuenta</h1>" + body + "<footer>Puedes cerrar esta página al terminar y volver a la app.</footer></main></body></html>";
    private static string Form(string userId, string code, string token, string? error = null) =>
        (error is null ? "" : "<p class='error' role='alert'>" + E(error) + "</p>") +
        "<p>Crea tu nueva contraseña de KuskaGo.</p><form method='post' action='/recover'>" +
        "<input type='hidden' name='__RequestVerificationToken' value='" + E(token) + "'>" +
        "<input type='hidden' name='userId' value='" + E(userId) + "'><input type='hidden' name='code' value='" + E(code) + "'>" +
        "<div class='rules' id='rules'><strong>Tu contraseña debe tener:</strong><ul><li>Entre 8 y 256 caracteres.</li><li>Al menos una minúscula (a-z).</li><li>Al menos un número (0-9).</li></ul></div>" +
        "<label>Nueva contraseña<input type='password' name='password' minlength='8' maxlength='256' pattern='(?=.*[a-z])(?=.*[0-9]).{8,256}' title='Usa 8 o más caracteres, una minúscula y un número' aria-describedby='rules' autocomplete='new-password' required></label>" +
        "<label>Repite la nueva contraseña<input type='password' name='confirmation' minlength='8' maxlength='256' autocomplete='new-password' required></label>" +
        "<p class='help'>No uses tu contraseña de Gmail. Al guardarla, esta será también tu contraseña para las copias de seguridad.</p><button type='submit'>Guardar nueva contraseña</button></form>";

    public static void Map(WebApplication app)
    {
        app.MapGet("/account-style.css", () => Results.Text(Css, "text/css"));
        app.MapGet("/verify-email", async (HttpContext context, UserManager<IdentityUser> users) => {
            var userId = context.Request.Query["userId"].ToString();
            var code = context.Request.Query["code"].ToString();
            if (userId.Length is < 1 or > 128 || code.Length is < 1 or > 4096)
                return Results.Content(Page("<p>El enlace no es válido. Solicita otra verificación desde KuskaGo.</p>"), "text/html", statusCode: 400);
            var user = await users.FindByIdAsync(userId);
            if (user is null) return Results.Content(Page("<p>El enlace no es válido o ha vencido.</p>"), "text/html", statusCode: 400);
            string decoded;
            try { decoded = Encoding.UTF8.GetString(WebEncoders.Base64UrlDecode(code)); }
            catch (FormatException) { return Results.Content(Page("<p>El enlace no es válido.</p>"), "text/html", statusCode: 400); }
            var result = await users.ConfirmEmailAsync(user, decoded);
            return result.Succeeded
                ? Results.Content(Page("<p>Correo verificado. Vuelve a KuskaGo y pulsa «Ya verifiqué mi correo» para completar la vinculación.</p>"), "text/html")
                : Results.Content(Page("<p>El enlace no es válido o ha vencido. Solicita otra verificación desde KuskaGo.</p>"), "text/html", statusCode: 400);
        }).RequireRateLimiting("identity");

        app.MapGet("/recover", (HttpContext context, IAntiforgery antiforgery) => {
            var userId = context.Request.Query["userId"].ToString();
            var code = context.Request.Query["code"].ToString();
            if (userId.Length is < 1 or > 128 || code.Length is < 1 or > 4096)
                return Results.Content(Page("<p>El enlace no es válido. Solicita uno nuevo desde KuskaGo.</p>"), "text/html", statusCode: 400);
            var token = antiforgery.GetAndStoreTokens(context).RequestToken!;
            var form = Form(userId, code, token);
            return Results.Content(Page(form), "text/html");
        }).RequireRateLimiting("identity");

        app.MapPost("/recover", async (HttpContext context, IAntiforgery antiforgery, UserManager<IdentityUser> users) => {
            try { await antiforgery.ValidateRequestAsync(context); }
            catch (AntiforgeryValidationException) { return Results.Content(Page("<p>Vuelve a abrir el enlace de recuperación e inténtalo nuevamente.</p>"), "text/html", statusCode: 400); }
            var form = await context.Request.ReadFormAsync();
            var userId = form["userId"].ToString(); var code = form["code"].ToString();
            var password = form["password"].ToString(); var confirmation = form["confirmation"].ToString();
            if (userId.Length is < 1 or > 128 || code.Length is < 1 or > 4096 || password.Length is < 8 or > 256 || password != confirmation || !password.Any(c => c is >= 'a' and <= 'z') || !password.Any(c => c is >= '0' and <= '9'))
                return Results.Content(Page(Form(userId, code, antiforgery.GetAndStoreTokens(context).RequestToken!, "Las contraseñas deben coincidir y tener al menos 8 caracteres, una minúscula y un número.")), "text/html", statusCode: 400);
            var user = await users.FindByIdAsync(userId);
            if (user is not { EmailConfirmed: true })
                return Results.Content(Page("<p>El enlace no es válido o ha vencido. Solicita uno nuevo.</p>"), "text/html", statusCode: 400);
            string decoded;
            try { decoded = Encoding.UTF8.GetString(WebEncoders.Base64UrlDecode(code)); }
            catch (FormatException) { return Results.Content(Page("<p>El enlace no es válido.</p>"), "text/html", statusCode: 400); }
            var result = await users.ResetPasswordAsync(user, decoded, password);
            if (result.Succeeded)
                return Results.Content(Page("<p>Contraseña actualizada. Vuelve a KuskaGo e inicia sesión con tu DNI y esta nueva contraseña. Úsala también para guardar o restaurar tu copia.</p>"), "text/html");
            if (result.Errors.Any(error => error.Code == "InvalidToken"))
                return Results.Content(Page("<p class='error' role='alert'>Este enlace ya se usó, venció o dejó de ser válido. Pide un enlace nuevo desde Recuperar contraseña y abre el mensaje más reciente.</p><p>Si ya cambiaste la contraseña con este enlace, vuelve a la app y usa la nueva.</p>"), "text/html", statusCode: 400);
            return Results.Content(Page(Form(userId, code, antiforgery.GetAndStoreTokens(context).RequestToken!, "No se guardó la contraseña. Usa entre 8 y 256 caracteres, al menos una minúscula (a-z), un número (0-9) y repítela igual. Si el error continúa, solicita un enlace nuevo.")), "text/html", statusCode: 400);
        }).RequireRateLimiting("identity");
    }
}
