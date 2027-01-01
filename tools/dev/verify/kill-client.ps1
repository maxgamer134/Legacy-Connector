# Kills the test client of ONE checkout and game directory: the java process whose command line mentions screenshotTestRunProgramArgs (written
# by ModDevGradle under the checkout's build directory) or the game directory, and this checkout's path. Other java processes are untouched.
param([Parameter(Mandatory = $true)][string]$Root, [Parameter(Mandatory = $true)][string]$GameDir)
$root = $Root.Replace('/', '\').TrimEnd('\')
# with the separator (checkout a is not checkout a-2), and never a client of a worktree below this checkout (as in kill-server.ps1)
$r = ($root + '\').ToLowerInvariant()
$nst = ($root + '\.claude\worktrees\').ToLowerInvariant()
# with the separator: run-verify-client\a must not match the client of run-verify-client\a-2
$gd = $GameDir.Replace('/', '\').TrimEnd('\') + '\'
# A client started directly (tools/dev/quick-shots.sh LAUNCH_FILE) names its own game directory (<dir>\.lc-launch\...): it is this game's client
# only when that directory is this one, so other clients of the checkout running at the same time (VERIFY_CLIENT_JOBS) stay up, also once this
# game's own client has exited already. A Gradle-started client names only the checkout's shared program-arguments file.
$mine = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {
    $c = $_.CommandLine
    if (-not $c) { return $false }
    # plain substring tests, case ignored: -like would read [ ] in a path as a wildcard class and miss a checkout named with brackets
    $n = $c.Replace('/', '\').ToLowerInvariant()
    $n.Contains($r) -and -not $n.Contains($nst) -and ($n.Contains($gd.ToLowerInvariant()) -or ($n.Contains('screenshottestrunprogramargs') -and -not $n.Contains('\.lc-launch\')))
})
$mine | ForEach-Object {
    Write-Host "killing client pid $($_.ProcessId)"
    Stop-Process -Id $_.ProcessId -Force
}
