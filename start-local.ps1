param([int]$Port = 8000, [string]$Model = 'qwen3:4b', [string]$OllamaUrl = 'http://127.0.0.1:11435')
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$models = Invoke-RestMethod "$OllamaUrl/api/tags" -TimeoutSec 5
if ($Model -notin @($models.models.name)) { throw "Model missing. Run: ollama pull $Model" }
$env:AGENT_API_KEY = 'ollama'
$env:AGENT_BASE_URL = "$OllamaUrl/v1"
if (!$env:EMBEDDING_BASE_URL) { $env:EMBEDDING_BASE_URL = $OllamaUrl }
$env:AGENT_MODEL = $Model
$env:PORT = "$Port"
mvn -q -DskipTests package
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
java -jar target/java-guide-agent-1.0.0.jar
exit $LASTEXITCODE
