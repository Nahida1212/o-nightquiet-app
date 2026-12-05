$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$root='src-tauri/gen/android/app/src/main'
if (!(Test-Path "$root/AndroidManifest.xml")) {
 npm.cmd run tauri -- android init
 if ($LASTEXITCODE) { throw 'Android init failed' }
}
$activity=Get-ChildItem "$root/java" -Recurse -Filter MainActivity.kt | Select-Object -First 1
if (!$activity -or !(Select-String -LiteralPath $activity.FullName -Pattern '^package app\.onightquiet\.mobile$')) { throw 'Unexpected Android package' }
Copy-Item android/*.kt $activity.DirectoryName -Force
[xml]$xml=Get-Content "$root/AndroidManifest.xml" -Raw
$ns='http://schemas.android.com/apk/res/android'
function put($parent,$tag,$name,$attrs) {
 $node=@($parent.ChildNodes | Where-Object {$_.LocalName -eq $tag -and $_.GetAttribute('name',$ns) -eq $name}) | Select-Object -First 1
 if (!$node) {$node=$xml.CreateElement($tag); [void]$parent.AppendChild($node)}
 [void]$node.SetAttribute('name',$ns,$name)
 foreach($key in $attrs.Keys){[void]$node.SetAttribute($key,$ns,$attrs[$key])}
 return $node
}
foreach($p in 'RECORD_AUDIO','FOREGROUND_SERVICE','FOREGROUND_SERVICE_MICROPHONE'){[void](put $xml.DocumentElement 'uses-permission' "android.permission.$p" @{})}
$app=$xml.manifest.application
[void](put $app 'activity' '.Panel' @{exported='false'})
[void](put $app 'service' '.Monitor' @{exported='false';foregroundServiceType='microphone'})
$n=put $app 'service' '.MediaAccess' @{exported='true';permission='android.permission.BIND_NOTIFICATION_LISTENER_SERVICE'}
if (!$n.SelectSingleNode('intent-filter')){$filter=$xml.CreateElement('intent-filter');[void]$n.AppendChild($filter);[void](put $filter 'action' 'android.service.notification.NotificationListenerService' @{})}
$xml.Save((Resolve-Path "$root/AndroidManifest.xml").Path)
