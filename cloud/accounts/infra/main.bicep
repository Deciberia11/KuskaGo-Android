targetScope = 'resourceGroup'

@description('Nombre publico y unico para el servicio independiente de cuentas.')
param appName string
param location string = resourceGroup().location
@allowed(['PostgreSql', 'SqlServer'])
param databaseProvider string = 'PostgreSql'
@description('Vacio crea F1 independiente. No compartir Kuidara sin revisar su impacto.')
param existingLinuxPlanId string = ''
@secure()
param accountsSqlConnection string
@secure()
param brevoApiKey string
@description('Remitente ya verificado en Brevo; nunca la contrasena de correo.')
param senderEmail string

resource freePlan 'Microsoft.Web/serverfarms@2023-12-01' = if (empty(existingLinuxPlanId)) {
  name: '${appName}-plan'
  location: location
  kind: 'linux'
  sku: {
    name: 'F1'
    tier: 'Free'
  }
  properties: { reserved: true }
}
resource site 'Microsoft.Web/sites@2023-12-01' = {
  name: appName
  location: location
  kind: 'app,linux'
  properties: {
    serverFarmId: empty(existingLinuxPlanId) ? freePlan!.id : existingLinuxPlanId
    httpsOnly: true
    siteConfig: {
      linuxFxVersion: 'DOTNETCORE|10.0'
      alwaysOn: false
      minTlsVersion: '1.2'
      scmMinTlsVersion: '1.2'
      ftpsState: 'Disabled'
    }
  }
}
// Use the actual Azure hostname, including secure unique default hostnames.
resource settings 'Microsoft.Web/sites/config@2023-12-01' = {
  parent: site
  name: 'appsettings'
  properties: {
    ASPNETCORE_ENVIRONMENT: 'Production'
    ASPNETCORE_FORWARDEDHEADERS_ENABLED: 'true'
    Accounts__PublicBaseUrl: 'https://${site.properties.defaultHostName}/'
    Accounts__KeyDirectory: '/home/kuskago-accounts-keys'
    Accounts__DatabaseProvider: databaseProvider
    AllowedHosts: site.properties.defaultHostName
    ConnectionStrings__Accounts: accountsSqlConnection
    Mail__ApiKey: brevoApiKey
    Mail__SenderEmail: senderEmail
    Mail__SenderName: 'KuskaGo'
    Mail__DailyLimit: '50'
    Mail__DailyRecipientLimit: '6'
    WEBSITE_RUN_FROM_PACKAGE: '1'
    WEBSITES_ENABLE_APP_SERVICE_STORAGE: 'true'
  }
}
resource ftpPolicy 'Microsoft.Web/sites/basicPublishingCredentialsPolicies@2023-12-01' = {
  parent: site
  name: 'ftp'
  properties: { allow: false }
}
resource scmPolicy 'Microsoft.Web/sites/basicPublishingCredentialsPolicies@2023-12-01' = {
  parent: site
  name: 'scm'
  properties: { allow: false }
}
output accountApiUrl string = 'https://${site.properties.defaultHostName}'
