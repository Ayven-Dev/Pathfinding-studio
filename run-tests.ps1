# Compile le code et les tests avec javac puis lance la suite. JDK 21 ou plus recent requis.
# Le code de sortie est non nul si un test echoue.
$ErrorActionPreference = "Stop"
if (-not (Get-Command javac -ErrorAction SilentlyContinue)) {
    throw "JDK introuvable : installer un JDK 21 ou plus recent, puis rouvrir le terminal."
}

$out = Join-Path $PSScriptRoot "out-test"
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Path $out | Out-Null

$sources = Get-ChildItem -Recurse -Filter *.java -Path (Join-Path $PSScriptRoot "src") |
    ForEach-Object { $_.FullName }
& javac -d $out --release 21 -encoding UTF-8 $sources
if ($LASTEXITCODE -ne 0) { throw "Echec de la compilation." }

& java -ea -cp $out com.pathfinding.TestRunner
exit $LASTEXITCODE
