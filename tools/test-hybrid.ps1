$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
mvn -q -DskipTests package
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$jar = (Resolve-Path target/java-guide-agent-1.0.0.jar).Path
New-Item -ItemType Directory -Force target/test-runtime | Out-Null
Push-Location target/test-runtime
try { jar xf $jar BOOT-INF/lib } finally { Pop-Location }
java -cp 'target/classes;target/test-classes;target/test-runtime/BOOT-INF/lib/*' guide.HybridSearchCheck
exit $LASTEXITCODE
