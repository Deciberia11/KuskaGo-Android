using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Design;

namespace KuskaGo.Accounts;

// Design-time only. Generating a migration/script does not connect to this address.
public class AccountDbDesignFactory : IDesignTimeDbContextFactory<AccountDb>
{
    public AccountDb CreateDbContext(string[] args) => new(new DbContextOptionsBuilder<AccountDb>()
        .UseSqlServer("Server=localhost;Database=KuskaGoAccountsDesign;Integrated Security=True;Encrypt=True;TrustServerCertificate=False")
        .Options);
}
