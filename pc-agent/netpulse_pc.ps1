# Developed by Syed MD Shad | Shad.Linux@Gmail.Com | +8801756684429
# NetPulse PC agent for Windows (no Python needed).
#   powershell -ExecutionPolicy Bypass -File netpulse_pc.ps1 setup     # paste GitHub token once
#   powershell -ExecutionPolicy Bypass -File netpulse_pc.ps1 install   # auto-start at every login
#   powershell -ExecutionPolicy Bypass -File netpulse_pc.ps1 run       # run now (samples every 30s)
param([string]$Cmd = "run")
$ErrorActionPreference = "Stop"
$dir = Join-Path $env:USERPROFILE ".netpulse"
$cfgPath = Join-Path $dir "config.json"
$statePath = Join-Path $dir "state.json"
New-Item -ItemType Directory -Force -Path $dir | Out-Null

function Load-Json($p) { if (Test-Path $p) { try { return Get-Content $p -Raw | ConvertFrom-Json } catch { } } return $null }

function Api($method, $url, $token, $body) {
    $h = @{ Authorization = "Bearer $token"; "User-Agent" = "netpulse-pc"; Accept = "application/vnd.github+json" }
    try {
        if ($body) {
            $r = Invoke-RestMethod -Method $method -Uri $url -Headers $h -ContentType "application/json" -Body ($body | ConvertTo-Json -Depth 6)
        } else {
            $r = Invoke-RestMethod -Method $method -Uri $url -Headers $h
        }
        return @{ code = 200; body = $r }
    } catch {
        $c = 0
        try { $c = [int]$_.Exception.Response.StatusCode } catch { }
        return @{ code = $c; body = $null }
    }
}

function Total-Bytes {
    $t = [int64]0
    foreach ($s in (Get-NetAdapter -Physical | Where-Object { $_.Status -eq "Up" } | Get-NetAdapterStatistics)) {
        $t += [int64]$s.ReceivedBytes + [int64]$s.SentBytes
    }
    return $t
}

function Ensure-Repo($cfg) {
    if ($cfg.repo) { return $cfg.repo }
    $me = Api "GET" "https://api.github.com/user" $cfg.token $null
    if ($me.code -ne 200) { throw "token rejected ($($me.code))" }
    $repo = "$($me.body.login)/netpulse-data"
    $chk = Api "GET" "https://api.github.com/repos/$repo" $cfg.token $null
    if ($chk.code -eq 404) {
        $mk = Api "POST" "https://api.github.com/user/repos" $cfg.token @{ name = "netpulse-data"; private = $true; auto_init = $true; description = "NetPulse usage data (private)" }
        if ($mk.code -ne 200 -and $mk.code -ne 201) { throw "could not create repo ($($mk.code))" }
    }
    $cfg | Add-Member -NotePropertyName repo -NotePropertyValue $repo -Force
    $cfg | ConvertTo-Json | Set-Content $cfgPath
    return $repo
}

function Push($cfg, $daily) {
    $repo = Ensure-Repo $cfg
    $fname = ($cfg.device -replace "[^A-Za-z0-9_-]", "_") + ".json"
    $url = "https://api.github.com/repos/$repo/contents/data/$fname"
    $cur = Api "GET" $url $cfg.token $null
    $merged = @{}
    $sha = $null
    if ($cur.code -eq 200) {
        $sha = $cur.body.sha
        try {
            $old = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String(($cur.body.content -replace "\s", ""))) | ConvertFrom-Json
            foreach ($p in $old.daily.PSObject.Properties) { $merged[$p.Name] = @([int64]$p.Value[0], [int64]$p.Value[1]) }
        } catch { }
    }
    foreach ($k in $daily.Keys) {
        $v = $daily[$k]
        if ($merged.ContainsKey($k)) {
            $merged[$k] = @([Math]::Max([int64]$merged[$k][0], [int64]$v[0]), [Math]::Max([int64]$merged[$k][1], [int64]$v[1]))
        } else { $merged[$k] = @([int64]$v[0], [int64]$v[1]) }
    }
    $payload = @{ device = $cfg.device; kind = "pc"; updated = [int64]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()); daily = $merged } | ConvertTo-Json -Depth 6 -Compress
    $body = @{ message = "sync $($cfg.device)"; content = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($payload)) }
    if ($sha) { $body.sha = $sha }
    $res = Api "PUT" $url $cfg.token $body
    if ($res.code -ne 200 -and $res.code -ne 201) { throw "push failed ($($res.code))" }
    return $merged
}

if ($Cmd -eq "setup") {
    Write-Host "Create a token: https://github.com/settings/tokens/new?scopes=repo&description=NetPulse"
    $tok = Read-Host "Paste GitHub token"
    $dev = Read-Host "Device name (default $env:COMPUTERNAME)"
    if (-not $dev) { $dev = $env:COMPUTERNAME }
    @{ token = $tok; device = $dev } | ConvertTo-Json | Set-Content $cfgPath
    Write-Host "Saved. Next: run 'install' to start automatically."
    exit
}
if ($Cmd -eq "install") {
    $act = New-ScheduledTaskAction -Execute "powershell.exe" -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$PSCommandPath`" run"
    $trg = New-ScheduledTaskTrigger -AtLogOn
    Register-ScheduledTask -TaskName "NetPulse" -Action $act -Trigger $trg -Force | Out-Null
    Start-ScheduledTask -TaskName "NetPulse"
    Write-Host "Installed. NetPulse PC agent now starts at every login."
    exit
}

$cfg = Load-Json $cfgPath
if (-not $cfg -or -not $cfg.token) { Write-Host "Run: netpulse_pc.ps1 setup"; exit 1 }
$daily = @{}
$last = $null
$st = Load-Json $statePath
if ($st) {
    $last = $st.last
    if ($st.daily) { foreach ($p in $st.daily.PSObject.Properties) { $daily[$p.Name] = @([int64]$p.Value[0], [int64]$p.Value[1]) } }
}
$lastPush = [DateTime]::MinValue
while ($true) {
    $now = Total-Bytes
    if ($null -ne $last) {
        $delta = if ($now -ge $last) { $now - $last } else { $now }
        $day = (Get-Date).ToString("yyyy-MM-dd")
        if (-not $daily.ContainsKey($day)) { $daily[$day] = @([int64]0, [int64]0) }
        $daily[$day] = @([int64]$daily[$day][0], [int64]$daily[$day][1] + [int64]$delta)
    }
    $last = $now
    if (((Get-Date) - $lastPush).TotalMinutes -ge 30) {
        try { $daily = Push $cfg $daily; $lastPush = Get-Date; Write-Host "$(Get-Date) pushed" } catch { Write-Host "$(Get-Date) $_" }
    }
    @{ last = $last; daily = $daily } | ConvertTo-Json -Depth 6 | Set-Content $statePath
    if ($Cmd -eq "once") { break }
    Start-Sleep -Seconds 30
}
