' Starts the Auto Workshop website (http://localhost:8080) in the background, with no window.
' To start it every time you sign in to Windows, put a shortcut to this file in your Startup
' folder (press Win+R, type shell:startup, press Enter).
' To stop the site, end "OpenJDK Platform binary" (javaw.exe) in Task Manager.
Set fso = CreateObject("Scripting.FileSystemObject")
Set shell = CreateObject("WScript.Shell")
shell.CurrentDirectory = fso.GetParentFolderName(WScript.ScriptFullName)
shell.Run "javaw -cp out com.autoshop.AutoShopServer", 0, False
