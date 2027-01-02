using KuskaGo.Accounts;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Xunit;

public class PostgresTests
{
    [Fact]
    public void ProductionRegistrationResolvesPostgresForIdentityWithoutConnecting()
    {
        var config = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string,string?> {
            ["Accounts:DatabaseProvider"] = "PostgreSql",
            ["ConnectionStrings:Accounts"] = "Host=example.test;Database=accounts;SSL Mode=VerifyFull"
        }).Build();
        var services = new ServiceCollection(); services.AddLogging();
        AccountDatabase.Register(services, config, false);
        using var provider = services.BuildServiceProvider();
        using var scope = provider.CreateScope();
        Assert.IsType<PostgresAccountDb>(scope.ServiceProvider.GetRequiredService<AccountDb>());
    }
    [Theory]
    [InlineData("Host=example.test;Database=accounts;SSL Mode=Disable")]
    [InlineData("Host=example.test;Database=accounts;SSL Mode=Require")]
    [InlineData("Host=example.test;Database=accounts;SSL Mode=VerifyFull;Include Error Detail=true")]
    [InlineData("Host=example.test;Database=accounts;SSL Mode=VerifyFull;Log Parameters=true")]
    public void ProductionRejectsUnverifiedTlsAndSensitiveLogs(string connection)
        => Assert.Throws<InvalidOperationException>(() => AccountDatabase.RequirePostgresTls(connection));

    [Fact]
    public void ProductionAcceptsVerifiedTlsWithoutOpeningConnection()
        => AccountDatabase.RequirePostgresTls("Host=example.test;Database=accounts;SSL Mode=VerifyFull");

    [Fact]
    public void PostgresSchemaUsesItsOwnMigrationsAndBinaryAttachments()
    {
        using var db = new PostgresAccountDbDesignFactory().CreateDbContext([]);
        var sql = db.Database.GenerateCreateScript();
        Assert.Contains("bytea", sql);
        Assert.Contains("timestamp with time zone", sql);
        Assert.DoesNotContain("nvarchar", sql);
        var migrations = db.Database.GetMigrations().ToArray();
        Assert.Single(migrations);
        Assert.EndsWith("_InitialPostgresAccounts", migrations[0]);
    }
}
