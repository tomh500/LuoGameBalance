param([string]$MasterJar = "$PSScriptRoot/../MCQQBridge/crossplay/build/SpigotMaster-0.4.10-java25.jar")
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25'
$env:PATH = "$env:JAVA_HOME/bin;$env:PATH"
Push-Location $PSScriptRoot
try {
    $master = (Resolve-Path -LiteralPath $MasterJar).Path
    & mvn -B install:install-file "-Dfile=$master" '-DgroupId=top.luotiany1' '-DartifactId=spigot-master' '-Dversion=0.4.10' '-Dpackaging=jar'
    if ($LASTEXITCODE) { throw 'Master API dependency installation failed' }
    & mvn -B verify
    if ($LASTEXITCODE) { throw 'Build or tests failed' }
} finally { Pop-Location }
