[CmdletBinding()]
param(
    [switch]$TestsOnly,
    [switch]$SkipTests,
    [string]$DeviceSerial
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$gradle = Join-Path $repoRoot "gradlew.bat"
$packageName = "com.wzyplay.store"

function Write-Step([string]$Message) {
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

function Invoke-Checked([string]$Command, [string[]]$Arguments) {
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Falha ao executar: $Command $($Arguments -join ' ') (exit $LASTEXITCODE)"
    }
}

if ($TestsOnly -and $SkipTests) {
    throw "Use -TestsOnly sem -SkipTests, pois os dois parâmetros se contradizem."
}

if (-not (Test-Path $gradle)) {
    throw "gradlew.bat não encontrado. Execute este script na raiz do repositório WzyPlay."
}

Push-Location $repoRoot
try {
    $branch = (& git branch --show-current 2>$null)
    if ($branch) {
        Write-Host "Branch atual: $branch" -ForegroundColor DarkGray
    }

    $changes = (& git status --porcelain 2>$null)
    if ($changes) {
        Write-Host "Há alterações locais. Elas serão preservadas; este script não faz checkout, pull, stash, reset ou commit." -ForegroundColor Yellow
    }

    if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
        throw "Java não encontrado no PATH. Configure o JDK 21 usado pelo projeto."
    }

    $adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
    if (-not $adb) {
        $sdk = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { $env:ANDROID_HOME }
        if ($sdk) {
            $candidate = Join-Path $sdk "platform-tools\adb.exe"
            if (Test-Path $candidate) { $adb = $candidate }
        }
    }

    $device = $null
    if (-not $TestsOnly -and $adb) {
        $deviceRows = @(& $adb devices 2>$null | Select-Object -Skip 1 | Where-Object { $_ -match "^\S+\s+device$" })
        if ($DeviceSerial) {
            $device = $deviceRows | Where-Object { $_ -match ("^" + [regex]::Escape($DeviceSerial) + "\s+device$") } | Select-Object -First 1
            if (-not $device) { throw "O dispositivo $DeviceSerial não está conectado ou não autorizou depuração USB." }
        } else {
            $device = $deviceRows | Select-Object -First 1
        }
        if ($device) { $device = ($device -split "\s+")[0] }
    }

    $tasks = @()
    if (-not $SkipTests) {
        $tasks += ":app:testDebugUnitTest"
        $tasks += ":app:lintDebug"
    }

    if ($TestsOnly) {
        Write-Step "Executando testes e Android Lint"
    } elseif ($device) {
        $tasks += ":app:installDebug"
        Write-Step "Validando, compilando e instalando no dispositivo $device"
    } else {
        $tasks += ":app:assembleDebug"
        Write-Step "Sem dispositivo Android conectado: validando e compilando o app"
    }

    Invoke-Checked $gradle ($tasks + @("--no-daemon"))

    if (-not $TestsOnly -and $device) {
        Write-Step "Abrindo WzyPlay no Android"
        Invoke-Checked $adb @("-s", $device, "shell", "monkey", "-p", $packageName, "1")
        Write-Host ""
        Write-Host "WzyPlay instalado e iniciado com sucesso." -ForegroundColor Green
    } elseif (-not $TestsOnly) {
        Write-Host ""
        Write-Host "Build concluído. Conecte um Android com Depuração USB e execute novamente para instalar e abrir o WzyPlay." -ForegroundColor Yellow
        Write-Host "Saída local: app\build\outputs\apk\debug\app-debug.apk" -ForegroundColor DarkGray
    } else {
        Write-Host ""
        Write-Host "Testes e Android Lint concluídos." -ForegroundColor Green
    }
}
finally {
    Pop-Location
}
