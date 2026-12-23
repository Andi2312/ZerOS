<#
.SYNOPSIS
  Regenerate the download block data for the site (docs/releases.js).

.DESCRIPTION
  Reads the releases of Andi2312/ZerOS through the GitHub CLI and writes
  docs/releases.js, which the site loads to render the "Downloads" block:
  one entry per device channel, one link per version inside it.

  Every release asset of a channel becomes a version. The label comes from
  $Labels when an asset is listed there, otherwise it is derived from the
  file name (ZerOS-I-<version>-<device>-...).

.EXAMPLE
  .\tools\site_releases.ps1
#>
param(
    [string]$Repo = 'Andi2312/ZerOS',
    [string]$Out = ''
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
if (-not $Out) { $Out = Join-Path $root 'docs\releases.js' }

$gh = (Get-Command gh -ErrorAction SilentlyContinue).Source
if (-not $gh) { $gh = 'C:\Program Files\GitHub CLI\gh.exe' }
if (-not (Test-Path $gh)) { throw 'gh not found' }

# Hand written labels for the files whose names do not parse nicely.
$Labels = @{
    'ZerOS-I-1.0-marmite-full-beta.zip'   = '1.0 Beta'
    'ZerOS-I-1.0-beta2-marmite-full.zip'  = '1.0 Beta 2 Patch 1'
    'ZerOS-I-1.0-beta2-a5xelte-full.zip'  = '1.0 Beta 2 Patch 1'
    'ZerOS-I-1.0-beta3-marmite-full.zip'  = '1.0 Beta 3'
    'ZerOS-I-1.0-beta3-a5xelte-full.zip'  = '1.0 Beta 3'
    'ZerOS-I-1.0-beta4-marmite-full.zip'  = '1.0 Beta 4'
    'ZerOS-I-1.0-beta4-a5xelte-full.zip'  = '1.0 Beta 4'
    'ZerOS-I-1.0-beta5-marmite-full.zip'  = '1.0 Beta 5'
    'ZerOS-I-1.0-beta5-a5xelte-full.zip'  = '1.0 Beta 5'
    'ZerOS-I-1.0-marmite-full.zip'        = '1.0'
    'ZerOS-I-1.0-a5xelte-full.zip'        = '1.0'
}

# Сборки, которые нельзя ставить: у них system.img = AOSP (выложены по ошибке).
# Отдаются на сайте пометкой "сборка не проверена" (index.html: v.disabled).
$Disabled = @(
    'ZerOS-I-1.0-marmite-full.zip'
    'ZerOS-I-1.0-beta5-marmite-full.zip'
)

$json = & $gh api "repos/$Repo/releases?per_page=100" 2>&1 | Out-String
$releases = $json | ConvertFrom-Json

$devices = [ordered]@{}
foreach ($rel in $releases) {
    if ($rel.draft) { continue }
    $assets = @($rel.assets | Where-Object { $_.name -like '*.zip' })
    if ($assets.Count -eq 0) { continue }

    # "ZerOS - Wileyfox Swift 2 (marmite)" -> name + code
    $name = $rel.name
    $code = $rel.tag_name
    if ($name -match '^(?<n>.+?)\s*\((?<c>[^)]+)\)\s*$') {
        $name = $Matches['n'].Trim()
        $code = $Matches['c'].Trim()
    }
    $name = $name -replace '^ZerOS\s*-\s*', ''

    if (-not $devices.Contains($code)) {
        $devices[$code] = [ordered]@{ code = $code; name = $name; versions = New-Object System.Collections.ArrayList }
    }

    $sorted = @($assets | Sort-Object -Property created_at -Descending)
    foreach ($a in $sorted) {
        $label = $Labels[$a.name]
        if (-not $label) {
            $label = $a.name -replace '^ZerOS-I-', '' -replace "-$([regex]::Escape($code))-.*$", '' -replace '-', ' '
        }
        [void]$devices[$code].versions.Add([ordered]@{
            label     = $label
            file      = $a.name
            size      = $a.size
            downloads = $a.download_count
            url       = $a.browser_download_url
            date      = $a.created_at
            disabled  = ($Disabled -contains $a.name)
        })
    }
}

$data = [ordered]@{
    generated = (Get-Date).ToString('yyyy-MM-dd')
    devices   = @($devices.Values)
}

$text = "window.ZEROS_RELEASES = " + ($data | ConvertTo-Json -Depth 6 -Compress) + ";`n"
[IO.File]::WriteAllText($Out, $text, (New-Object Text.UTF8Encoding($false)))

# Browsers cache releases.js for minutes after a deploy, so the page keeps
# showing the previous build. Bump the query in the script tag each time the
# data is regenerated.
$index = Join-Path $root 'docs\index.html'
if (Test-Path -LiteralPath $index) {
    $html = [IO.File]::ReadAllText($index)
    $stamp = (Get-Date).ToString('yyyyMMddHHmmss')
    $new = [regex]::Replace($html, '<script src="releases\.js[^"]*"></script>',
        '<script src="releases.js?v=' + $stamp + '"></script>')
    if ($new -ne $html) {
        [IO.File]::WriteAllText($index, $new, (New-Object Text.UTF8Encoding($false)))
    }
}

Write-Host ("OK: {0}" -f $Out)

