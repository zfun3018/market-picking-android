$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if (-not (Test-Path -LiteralPath '.env')) { throw '请先按 docs/飞书配置教程.md 创建 .env。' }
if (-not (Test-Path -LiteralPath 'gateway/tables.local.json')) { Copy-Item -LiteralPath 'gateway/tables.example.json' -Destination 'gateway/tables.local.json' }
Write-Host '保持此进程运行，手机与电脑连接同一网络。可尝试以下服务地址：'
Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue | Where-Object {
    $_.IPAddress -match '^(192\.168\.|10\.|172\.(1[6-9]|2[0-9]|3[01])\.)' -and $_.InterfaceAlias -notmatch 'vEthernet|TUN|Loopback'
} | ForEach-Object { Write-Host ('http://{0}:4178' -f $_.IPAddress) }
Write-Host '服务访问令牌在项目根目录 .env 的 MARKET_ACCESS_TOKEN 项中，不是飞书应用密钥。'
& node --env-file=.env gateway/server.mjs
