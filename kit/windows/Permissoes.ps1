# Pure parsers. Unknown and denied are distinct. Never combine Android profiles.
function Get-Grant([string]$Dump,[string]$Permission,[string]$Profile) {
    if ($Profile -notmatch '^\d+$') { return 'desconhecido' }
    $section = ''
    $userId = ''
    $values = @()
    $pattern = '^android\.permission\.' + [regex]::Escape($Permission) + ':\s+granted=(true|false)\b'
    foreach ($line in ($Dump -split '\r?\n')) {
        $v = $line.Trim()
        if ($v -match '^User (\d+):') { $userId = $Matches[1]; $section = ''; continue }
        if ($v -eq 'install permissions:') { $section = 'install'; continue }
        if ($v -eq 'runtime permissions:') { $section = 'runtime'; continue }
        if ($v -match $pattern) {
            if ($section -eq 'install' -or ($section -eq 'runtime' -and $userId -eq $Profile)) {
                $values += $Matches[1]
            }
        } elseif ($v -match ':$') { $section = '' }
    }
    $unique = @($values | Sort-Object -Unique)
    if ($unique.Count -ne 1) { return 'desconhecido' }
    if ($unique[0] -eq 'true') { return 'concedida' }
    return 'negada'
}
function Test-ShellIdentity([string]$Uid,[string]$Packages) {
    return ($Uid -eq '2000' -and $Packages -match '(?m)^package:com\.android\.shell\s+uid:2000\s*$')
}
function Get-MicMode([string]$Raw) {
    $modes = @([regex]::Matches($Raw,'(?im)\bRECORD_AUDIO:\s*(allow|ignore|deny|default|foreground|errored)\b') | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique)
    if ($modes.Count -eq 0) { return 'desconhecido' }
    return ($modes -join ', ')
}

function Test-MicRestriction([string]$Modes) {
    return [bool]($Modes -match '(?i)(^|,\s*)(deny|ignore|errored)(,|$)')
}
