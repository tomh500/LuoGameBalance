param([Parameter(Mandatory=$true)][int]$ServerProcessId)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$java = 'C:/Program Files/Java/jdk-25/bin'
$api = "$env:USERPROFILE/.m2/repository/org/spigotmc/spigot-api/26.2-R0.1-SNAPSHOT/spigot-api-26.2-R0.1-SNAPSHOT.jar"
$classes = "$root/target/runtime-probe-$([Guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force -Path $classes | Out-Null
& "$java/javac.exe" --release 25 -encoding UTF-8 -cp $api -d $classes "$PSScriptRoot/BalanceRuntimeAttach.java" "$PSScriptRoot/BalanceRuntimeProbe.java"
if ($LASTEXITCODE) { throw 'Probe compilation failed' }
$probe = "$root/target/runtime-probe-$([Guid]::NewGuid().ToString('N')).jar"
& "$java/jar.exe" cfm $probe "$PSScriptRoot/probe-manifest.mf" -C $classes .
if ($LASTEXITCODE) { throw 'Probe packaging failed' }
$report = "$root/target/probe-$([Guid]::NewGuid().ToString('N')).txt"
& "$java/java.exe" -cp $classes BalanceRuntimeAttach $ServerProcessId $probe $report
if ($LASTEXITCODE) { throw 'Probe attach failed' }
for ($attempt=0; $attempt -lt 40; $attempt++) {
    if (Test-Path -LiteralPath $report) {
        $result = Get-Content -LiteralPath $report -Raw
        Write-Output $result
        if (!$result.StartsWith('PASS ')) { throw 'Runtime assertions failed' }
        return
    }
    Start-Sleep -Milliseconds 500
}
throw "No runtime report at $report"
