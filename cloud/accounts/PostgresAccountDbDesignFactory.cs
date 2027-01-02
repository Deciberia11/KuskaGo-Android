using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Design;

namespace KuskaGo.Accounts;

// Design-time only; no connection is made when generating PostgreSQL migrations.
public class PostgresAccountDbDesignFactory : IDesignTimeDbContextFactory<PostgresAccountDb>
{
    public PostgresAccountDb CreateDbContext(string[] args) => new(new DbContextOptionsBuilder<PostgresAccountDb>()
        .UseNpgsql("Host=localhost;Database=kuskago_design;Username=design;SSL Mode=VerifyFull",
            pg => pg.SetPostgresVersion(17, 0)).Options);
}
