$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$root=(Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$out=Join-Path $root 'deliverables'
New-Item -ItemType Directory -Path $out -Force | Out-Null
$destination=Join-Path $out ('SmartCourse-source-'+(Get-Date -Format 'yyyyMMdd-HHmmss')+'.zip')
$archive=[IO.Compression.ZipFile]::Open($destination,[IO.Compression.ZipArchiveMode]::Create)
try {
    $files=foreach($dir in 'backend/src','frontend/src','frontend/tests','database','scripts','docs') {
        Get-ChildItem -LiteralPath (Join-Path $root $dir) -File -Recurse
    }
    $files+=foreach($file in 'backend/pom.xml','frontend/package.json','frontend/package-lock.json',
        'frontend/vite.config.ts','frontend/tsconfig.json','frontend/index.html','README.md','AGENTS.md','.gitignore') {
        Get-Item -LiteralPath (Join-Path $root $file)
    }
    foreach($file in $files){
        $relative=$file.FullName.Substring($root.Length+1).Replace('\','/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$file.FullName,'SmartCourse/'+$relative,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally { $archive.Dispose() }
Write-Host $destination
