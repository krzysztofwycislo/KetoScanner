param([switch]$Rollback)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$Remote = 'carbpeek'
$MetaUrl = 'https://api.carbpeek.app/v1/meta'

function Invoke-Native {
    param(
        [Parameter(Mandatory = $true)][string]$Command,
        [string[]]$Arguments = @()
    )
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Command $($Arguments -join ' ') failed with exit code $LASTEXITCODE"
    }
}

function Get-Repository {
    (Invoke-Native -Command 'git' -Arguments @('-C', $PSScriptRoot, 'rev-parse', '--show-toplevel')).Trim()
}

function Assert-Ready {
    param([string]$Repository)
    & docker version --format '{{.Server.Version}}' | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw 'Docker does not answer. Start Docker Desktop and try again.'
    }
    $files = Invoke-Native -Command 'git' -Arguments @(
        '-C', $Repository, 'ls-tree', '--name-only', 'master', 'server/deploy/'
    )
    if (-not $files) {
        throw 'The local master has no server/deploy. Put develop into master first.'
    }
}

function Export-Master {
    param([string]$Repository, [string]$WorkDir)
    $archive = Join-Path $WorkDir 'source.tar'
    $source = Join-Path $WorkDir 'source'
    New-Item -ItemType Directory -Path $source | Out-Null
    Invoke-Native -Command 'git' -Arguments @('-C', $Repository, 'archive', '--format=tar', '-o', $archive, 'master')
    Invoke-Native -Command "$env:SystemRoot\System32\tar.exe" -Arguments @('-xf', $archive, '-C', $source)
    $source
}

function Test-Source {
    param([string]$Source)
    $gradle = Join-Path $Source 'gradlew.bat'
    Invoke-Native -Command $gradle -Arguments @('--no-daemon', '-p', (Join-Path $Source 'shared'), 'test')
    Invoke-Native -Command $gradle -Arguments @('--no-daemon', '-p', (Join-Path $Source 'server'), 'build')
    Invoke-Native -Command $gradle -Arguments @('--no-daemon', '-p', (Join-Path $Source 'server'), 'integrationTest')
}

function Build-Image {
    param([string]$Source, [string]$Commit)
    Invoke-Native -Command 'docker' -Arguments @(
        'build',
        '-f', (Join-Path $Source 'server\Dockerfile'),
        '--build-arg', "SERVER_VERSION=$Commit",
        '-t', "carbpeek-server:$Commit",
        $Source
    )
}

function New-Upload {
    param([string]$Source, [string]$WorkDir, [string]$Commit)
    $upload = Join-Path $WorkDir "carbpeek-$Commit"
    New-Item -ItemType Directory -Path $upload | Out-Null
    Copy-Item -Path (Join-Path $Source 'server\deploy\*') -Destination $upload -Force
    Copy-Item -Path (Join-Path $Source 'server\deploy\.env.example') -Destination $upload -Force
    $image = Join-Path $upload 'image.tar'
    Invoke-Native -Command 'docker' -Arguments @('save', '-o', $image, "carbpeek-server:$Commit")
}

function Send-Upload {
    param([string]$WorkDir, [string]$Commit)
    Push-Location $WorkDir
    try {
        Invoke-Native -Command 'scp' -Arguments @('-r', "carbpeek-$Commit", "${Remote}:")
    } finally {
        Pop-Location
    }
    Invoke-Native -Command 'ssh' -Arguments @('-t', $Remote, "sudo bash carbpeek-$Commit/deploy.sh $Commit")
}

function Test-Version {
    param([string]$Expected)
    try {
        $version = (Invoke-RestMethod -Uri $MetaUrl -TimeoutSec 15).serverVersion
    } catch {
        Write-Warning "$MetaUrl did not answer: $($_.Exception.Message)"
        return
    }
    if ($Expected -and $version -ne $Expected) {
        Write-Warning "$MetaUrl reports $version instead of $Expected."
    } else {
        Write-Host "$MetaUrl reports $version."
    }
}

function Remove-Leftovers {
    param([string]$WorkDir, [string]$Commit)
    try {
        Remove-Item -Recurse -Force -Path $WorkDir
    } catch {
        Write-Warning "$WorkDir was not deleted: $($_.Exception.Message)"
    }
    & docker image rm "carbpeek-server:$Commit" | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Warning "The image carbpeek-server:$Commit was not deleted from this PC."
    }
}

function Publish-Master {
    $repository = Get-Repository
    Assert-Ready -Repository $repository
    $commit = (Invoke-Native -Command 'git' -Arguments @('-C', $repository, 'rev-parse', 'master')).Trim()
    $title = Invoke-Native -Command 'git' -Arguments @('-C', $repository, 'log', '-1', '--format=%s', 'master')
    Write-Host "Deploying master $commit $title"
    $workDir = Join-Path $env:TEMP "carbpeek-deploy-$([guid]::NewGuid())"
    New-Item -ItemType Directory -Path $workDir | Out-Null
    try {
        $source = Export-Master -Repository $repository -WorkDir $workDir
        Test-Source -Source $source
        Build-Image -Source $source -Commit $commit
        New-Upload -Source $source -WorkDir $workDir -Commit $commit
        Send-Upload -WorkDir $workDir -Commit $commit
    } finally {
        Remove-Leftovers -WorkDir $workDir -Commit $commit
    }
    Test-Version -Expected $commit
}

function Undo-Deploy {
    Invoke-Native -Command 'ssh' -Arguments @('-t', $Remote, 'sudo /srv/carbpeek/current/deploy.sh --rollback')
    Test-Version -Expected ''
}

if ($Rollback) {
    Undo-Deploy
} else {
    Publish-Master
}
