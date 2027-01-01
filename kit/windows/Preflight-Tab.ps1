# Windows PowerShell 5.1+ / PowerShell 7. Read-only Android queries.
[CmdletBinding()]
param([string]$Adb = 'adb', [switch]$Json)
$ErrorActionPreference = 'Stop'
$exe = (Get-Command $Adb -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
$devices = @(& $exe devices 2>$null)
if ($LASTEXITCODE -ne 0) { throw 'Falha no adb devices.' }
$rows = @($devices | Where-Object { $_ -match '^\S+\s+\S+' -and $_ -notmatch '^List of devices|^\*' })
if ($rows.Count -ne 1 -or $rows[0] -notmatch '^(\S+)\s+device\s*$') {
    throw 'Conecte um unico Tab autorizado. Verifique adb devices.'
}
$serial = $Matches[1]
function Read-Tab([string[]]$Query) {
    $lines = @(& $exe -s $serial shell @Query 2>$null)
    if ($LASTEXITCODE -ne 0) { return '' }
    return ($lines -join [Environment]::NewLine).Trim()
}
function Get-PropertyValue([string]$Key) {
    $v = Read-Tab @('getprop',$Key)
    if ($v -match '^[0-9A-Za-z._-]{1,32}$') { return $v }
    return 'desconhecido'
}
. (Join-Path $PSScriptRoot 'Permissoes.ps1')
$model = Get-PropertyValue 'ro.product.model'
if ($model -notmatch '^SM-X82[068]([A-Z0-9]*)$') { throw 'Modelo fora da lista do Tab S10+ SM-X820/X826/X828. Confira o aparelho.' }
$uid = Read-Tab @('id','-u')
$profile = Read-Tab @('am','get-current-user')
$packages = Read-Tab @('cmd','package','list','packages','-U','--user','0','com.android.shell')
$verified = Test-ShellIdentity $uid $packages
$report = [ordered]@{
    Modelo = $model
    Android = Get-PropertyValue 'ro.build.version.release'
    API = Get-PropertyValue 'ro.build.version.sdk'
    OneUI_bruto = Get-PropertyValue 'ro.build.version.oneui'
    Shell_UID_2000 = ($uid -eq '2000')
    Shell_pacote_confirmado = $verified
    Origem = 'Pacote do UID da sessao ADB. Confira o UID do servico no A02.'
}
$app = Read-Tab @('dumpsys','package','lab.tab.capture')
$shellDump = Read-Tab @('dumpsys','package','com.android.shell')
$report['Versao'] = if ($app -match '(?m)^\s*versionName=([0-9.]+)\s*$') { $Matches[1] } else { 'desconhecido' }
$report['Codigo'] = if ($app -match '(?m)^\s*versionCode=(\d+)\b') { $Matches[1] } else { 'desconhecido' }
$report['Versao_013'] = ($report.Versao -eq '0.1.3' -and $report.Codigo -eq '4')
$report['Versao_014'] = ($report.Versao -eq '0.1.4' -and $report.Codigo -eq '5')
$report['App_RECORD_AUDIO'] = Get-Grant $app RECORD_AUDIO $profile
foreach ($p in @('RECORD_AUDIO','CAPTURE_AUDIO_OUTPUT','CAPTURE_VOICE_COMMUNICATION_OUTPUT','MODIFY_AUDIO_ROUTING','BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION')) {
    $report["Shell_$p"] = if ($verified) { Get-Grant $shellDump $p '0' } else { 'desconhecido' }
}
$report['AppOps_Shell'] = if ($verified) { Get-MicMode (Read-Tab @('cmd','appops','get','2000','RECORD_AUDIO')) } else { 'desconhecido' }
$report['AppOps_App'] = if ($profile -match '^\d+$') { Get-MicMode (Read-Tab @('cmd','appops','get','--user',$profile,'lab.tab.capture','RECORD_AUDIO')) } else { 'desconhecido' }
$alerts = foreach ($target in @('AppOps_Shell','AppOps_App')) {
    if (Test-MicRestriction $report[$target]) { "$target restringe RECORD_AUDIO" }
}
$report['AlertasAppOps'] = @($alerts)
if ($Json) { [pscustomobject]$report | ConvertTo-Json } else { [pscustomobject]$report | Format-List }
