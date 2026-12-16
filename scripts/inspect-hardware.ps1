param([int]$SampleSeconds = 5)
$ErrorActionPreference = 'Continue'
Write-Output 'CPU'
Get-CimInstance Win32_Processor | Select-Object Name,NumberOfCores,NumberOfLogicalProcessors
Write-Output 'RAM and storage'
Get-CimInstance Win32_ComputerSystem | Select-Object @{N='RAM_GiB';E={[math]::Round($_.TotalPhysicalMemory/1GB,1)}}
Get-CimInstance Win32_OperatingSystem | Select-Object @{N='FreeRAM_GiB';E={[math]::Round($_.FreePhysicalMemory/1MB,1)}}
Get-PSDrive -PSProvider FileSystem | Select-Object Name,@{N='Free_GiB';E={[math]::Round($_.Free/1GB,1)}}
Write-Output 'GPU and driver'
Get-CimInstance Win32_VideoController | Select-Object Name,DriverVersion
if (Get-Command nvidia-smi -ErrorAction SilentlyContinue) {
    nvidia-smi --query-gpu=name,driver_version,memory.total,memory.used,memory.free,utilization.gpu --format=csv
} else {
    Write-Output 'NVIDIA telemetry unavailable. Use Task Manager > Performance > GPU for dedicated memory.'
}
Write-Output 'Python and Ollama'
Get-Command python,py,ollama -ErrorAction SilentlyContinue | Select-Object Name,Source
if (Get-Command py -ErrorAction SilentlyContinue) { py -0p }
if (Get-Command ollama -ErrorAction SilentlyContinue) { ollama --version; ollama ps }
try { Invoke-RestMethod http://127.0.0.1:11434/api/version -TimeoutSec 3 } catch { Write-Output 'Ollama API unavailable' }
Write-Output 'Java processes (includes Minecraft and other Java applications)'
$before = @{}
Get-Process java,javaw -ErrorAction SilentlyContinue | ForEach-Object { $before[$_.Id] = $_.CPU }
Start-Sleep -Seconds $SampleSeconds
Get-Process java,javaw -ErrorAction SilentlyContinue | ForEach-Object {
    $delta = if ($before.ContainsKey($_.Id)) { $_.CPU - $before[$_.Id] } else { 0 }
    [pscustomobject]@{ PID=$_.Id; Name=$_.Name; WorkingSetGiB=[math]::Round($_.WorkingSet64/1GB,2); CPU_PercentOfMachine=[math]::Round(100*$delta/$SampleSeconds/[Environment]::ProcessorCount,1) }
}
