using Microsoft.AspNetCore.Identity;
using Microsoft.AspNetCore.Identity.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore;

namespace KuskaGo.Accounts;

public class AccountDb : IdentityDbContext<IdentityUser>
{
    public AccountDb(DbContextOptions<AccountDb> options) : base(options) { }
    protected AccountDb(DbContextOptions options) : base(options) { }
    public DbSet<MailQuota> MailQuotas => Set<MailQuota>();
    public DbSet<BackupHead> BackupHeads => Set<BackupHead>();
    public DbSet<BackupSnapshot> BackupSnapshots => Set<BackupSnapshot>();
    public DbSet<BackupAttachment> BackupAttachments => Set<BackupAttachment>();
    protected override void OnModelCreating(ModelBuilder builder)
    {
        base.OnModelCreating(builder);
        // Bounded generated IDs keep composite SQL Server primary keys below 900 bytes.
        builder.Entity<IdentityUser>().Property(x => x.Id).HasMaxLength(128);
        builder.Entity<IdentityRole>().Property(x => x.Id).HasMaxLength(128);
        builder.Entity<IdentityUserRole<string>>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<IdentityUserRole<string>>().Property(x => x.RoleId).HasMaxLength(128);
        builder.Entity<IdentityUserClaim<string>>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<IdentityRoleClaim<string>>().Property(x => x.RoleId).HasMaxLength(128);
        builder.Entity<IdentityUserLogin<string>>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<IdentityUserLogin<string>>().Property(x => x.LoginProvider).HasMaxLength(128);
        builder.Entity<IdentityUserLogin<string>>().Property(x => x.ProviderKey).HasMaxLength(128);
        builder.Entity<IdentityUserToken<string>>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<IdentityUserToken<string>>().Property(x => x.LoginProvider).HasMaxLength(128);
        builder.Entity<IdentityUserToken<string>>().Property(x => x.Name).HasMaxLength(128);
        builder.Entity<MailQuota>().HasKey(q => q.Key);
        builder.Entity<MailQuota>().Property(q => q.Key).HasMaxLength(90);
        builder.Entity<BackupHead>().HasKey(x => x.UserId);
        builder.Entity<BackupHead>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<BackupHead>().Property(x => x.Revision).IsConcurrencyToken();
        builder.Entity<BackupHead>().HasOne<IdentityUser>().WithMany().HasForeignKey(x => x.UserId).OnDelete(DeleteBehavior.Cascade);
        builder.Entity<BackupSnapshot>().HasKey(x => new { x.UserId, x.Revision });
        builder.Entity<BackupSnapshot>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<BackupSnapshot>().Property(x => x.ManifestHash).HasMaxLength(64);
        builder.Entity<BackupSnapshot>().HasOne<IdentityUser>().WithMany().HasForeignKey(x => x.UserId).OnDelete(DeleteBehavior.Cascade);
        builder.Entity<BackupAttachment>().HasKey(x => new { x.UserId, x.Revision, x.FileId });
        builder.Entity<BackupAttachment>().Property(x => x.UserId).HasMaxLength(128);
        builder.Entity<BackupAttachment>().Property(x => x.FileId).HasMaxLength(64);
        builder.Entity<BackupAttachment>().HasOne<BackupSnapshot>().WithMany()
            .HasForeignKey(x => new { x.UserId, x.Revision }).OnDelete(DeleteBehavior.Cascade);
    }
}

// Distinct context type isolates PostgreSQL migrations from the SQL Server history.
public class PostgresAccountDb(DbContextOptions<PostgresAccountDb> options) : AccountDb(options) { }

public class MailQuota
{
    public string Key { get; set; } = "";
    public int Count { get; set; }
}
