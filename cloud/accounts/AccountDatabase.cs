using Microsoft.EntityFrameworkCore;
using Npgsql;

namespace KuskaGo.Accounts;

public static class AccountDatabase
{
    public static void Register(IServiceCollection services, IConfiguration config, bool testing)
    {
        var connection = config.GetConnectionString("Accounts") ?? "";
        if (testing) {
            services.AddDbContext<AccountDb>(o => o.UseSqlite(connection));
            return;
        }
        var provider = config["Accounts:DatabaseProvider"] ?? "SqlServer";
        if (string.IsNullOrWhiteSpace(connection)) throw new InvalidOperationException("Falta la conexión privada de cuentas.");
        if (provider.Equals("PostgreSql", StringComparison.OrdinalIgnoreCase)) {
            RequirePostgresTls(connection);
            services.AddDbContext<PostgresAccountDb>(o => o.UseNpgsql(connection, pg => pg.SetPostgresVersion(17, 0)));
            services.AddScoped<AccountDb>(sp => sp.GetRequiredService<PostgresAccountDb>());
        } else if (provider.Equals("SqlServer", StringComparison.OrdinalIgnoreCase)) {
            services.AddDbContext<AccountDb>(o => o.UseSqlServer(connection));
        } else {
            throw new InvalidOperationException("Proveedor de cuentas no reconocido: configura PostgreSql o SqlServer.");
        }
    }

    public static void RequirePostgresTls(string connection)
    {
        try {
            var options = new NpgsqlConnectionStringBuilder(connection);
            if (options.SslMode != SslMode.VerifyFull || string.IsNullOrWhiteSpace(options.Host)
                || string.IsNullOrWhiteSpace(options.Database) || options.IncludeErrorDetail || options.LogParameters)
                throw new ArgumentException();
        } catch (Exception e) when (e is ArgumentException or FormatException) {
            // Never include the original connection string or inner exception in startup logs.
            throw new InvalidOperationException("PostgreSQL requiere Host, Database y SSL Mode=VerifyFull; no habilites detalle de errores ni registro de parámetros.");
        }
    }
}
