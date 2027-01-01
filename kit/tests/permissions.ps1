$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot '../windows/Permissoes.ps1')
$fixture=@'
  install permissions:
    android.permission.CAPTURE_AUDIO_OUTPUT: granted=true
    android.permission.MODIFY_AUDIO_ROUTING: granted=false
  User 0: installed=true
    runtime permissions:
      android.permission.RECORD_AUDIO: granted=true, flags=[ ]
  User 10: installed=true
    runtime permissions:
      android.permission.RECORD_AUDIO: granted=false
'@
if ((Get-Grant $fixture 'RECORD_AUDIO' 0) -ne 'concedida') {throw 'user0'}
if ((Get-Grant $fixture 'RECORD_AUDIO' 10) -ne 'negada') {throw 'user10'}
if ((Get-Grant $fixture 'RECORD_AUDIO' 11) -ne 'desconhecido') {throw 'missing'}
if ((Get-Grant $fixture 'CAPTURE_AUDIO_OUTPUT' 0) -ne 'concedida') {throw 'install'}
if ((Get-Grant $fixture 'MODIFY_AUDIO_ROUTING' 0) -ne 'negada') {throw 'routing'}
if ((Get-Grant $fixture 'BYPASS_CONCURRENT_RECORD_AUDIO_RESTRICTION' 0) -ne 'desconhecido') {throw 'unknown'}
if (!(Test-ShellIdentity 2000 'package:com.android.shell uid:2000')) {throw 'shell'}
if (Test-ShellIdentity 2000 'package:com.android.shell uid:12000') {throw 'uid'}
if (Test-ShellIdentity 0 'package:com.android.shell uid:2000') {throw 'root'}
if ((Get-MicMode 'RECORD_AUDIO: allow; time=1') -ne 'allow') { throw 'mode' }
if ((Get-MicMode 'No operations.') -ne 'desconhecido') { throw 'missing op' }
$tokens=$null
$errors=$null
[void][System.Management.Automation.Language.Parser]::ParseFile((Resolve-Path (Join-Path $PSScriptRoot '../windows/Preflight-Tab.ps1')), [ref]$tokens,[ref]$errors)
if ($errors.Count) {throw $errors[0]}
foreach ($mode in @('deny','ignore','errored','allow, deny')) {
    if (!(Test-MicRestriction $mode)) {throw "missing warning $mode"}
}
foreach ($mode in @('allow','foreground','default','desconhecido')) {
    if (Test-MicRestriction $mode) {throw "false warning $mode"}
}
'19 checks + syntax OK'
