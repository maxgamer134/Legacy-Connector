# Kills the headless test server of ONE checkout: the java process whose command line mentions serverSubTestRunProgramArgs
# (the program-args file ModDevGradle writes under the checkout's build directory) and that checkout's path. Other java processes are untouched.
param([Parameter(Mandatory = $true)][string]$Root)
$root = $Root.Replace('/', '\').TrimEnd('\')
# worktrees live below the main checkout (.claude\worktrees\<name>): their servers mention the main path too and must be left alone
$nested = $root + '\.claude\worktrees\'
# plain substring tests, case ignored: -like would read [ ] in a path as a wildcard class and miss a checkout named with brackets
$r = ($root + '\').ToLowerInvariant()
$nst = $nested.ToLowerInvariant()
Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {
    $c = $_.CommandLine
    if (-not $c) { return $false }
    $c = $c.Replace('/', '\').ToLowerInvariant()
    $c.Contains('serversubtestrunprogramargs') -and $c.Contains($r) -and -not $c.Contains($nst)
} | ForEach-Object {
    Write-Host "killing server pid $($_.ProcessId)"
    Stop-Process -Id $_.ProcessId -Force
}
