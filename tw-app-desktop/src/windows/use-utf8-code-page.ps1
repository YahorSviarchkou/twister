# Adds the UTF-8 code page to the manifest of the launcher that jpackage made. Java loads its libraries through
# functions of Windows that take the code page of the process: without it a program installed for a user whose name is
# outside the code page of the system, such as a Georgian one on a Russian Windows, does not start. Needs Windows 10
# 1903; older ones ignore the element.
param([Parameter(Mandatory)] [string] $Exe)
$ErrorActionPreference = 'Stop'

Add-Type -TypeDefinition @'
using System;
using System.ComponentModel;
using System.Runtime.InteropServices;
using System.Text;

public static class ManifestEditor {
    const int RT_MANIFEST = 24;
    const int ID = 1;
    const uint AS_DATAFILE = 2;

    delegate bool LanguageFound(IntPtr module, IntPtr type, IntPtr name, ushort language, IntPtr parameter);

    [DllImport("kernel32", CharSet = CharSet.Unicode, SetLastError = true)]
    static extern IntPtr LoadLibraryExW(string file, IntPtr reserved, uint flags);
    [DllImport("kernel32", SetLastError = true)]
    static extern bool FreeLibrary(IntPtr module);
    [DllImport("kernel32", SetLastError = true)]
    static extern bool EnumResourceLanguagesW(IntPtr module, IntPtr type, IntPtr name, LanguageFound found, IntPtr parameter);
    [DllImport("kernel32", SetLastError = true)]
    static extern IntPtr FindResourceExW(IntPtr module, IntPtr type, IntPtr name, ushort language);
    [DllImport("kernel32", SetLastError = true)]
    static extern IntPtr LoadResource(IntPtr module, IntPtr resource);
    [DllImport("kernel32")]
    static extern IntPtr LockResource(IntPtr data);
    [DllImport("kernel32", SetLastError = true)]
    static extern uint SizeofResource(IntPtr module, IntPtr resource);
    [DllImport("kernel32", CharSet = CharSet.Unicode, SetLastError = true)]
    static extern IntPtr BeginUpdateResourceW(string file, bool deleteExisting);
    [DllImport("kernel32", SetLastError = true)]
    static extern bool UpdateResourceW(IntPtr update, IntPtr type, IntPtr name, ushort language, byte[] data, uint size);
    [DllImport("kernel32", SetLastError = true)]
    static extern bool EndUpdateResourceW(IntPtr update, bool discard);

    static void Require(bool done) {
        if (!done) throw new Win32Exception(Marshal.GetLastWin32Error());
    }

    public static void Insert(string file, string before, string added) {
        ushort language = 0;
        string manifest;
        IntPtr module = LoadLibraryExW(file, IntPtr.Zero, AS_DATAFILE);
        Require(module != IntPtr.Zero);
        try {
            Require(EnumResourceLanguagesW(module, (IntPtr) RT_MANIFEST, (IntPtr) ID,
                (m, t, n, found, p) => { language = found; return true; }, IntPtr.Zero));
            IntPtr resource = FindResourceExW(module, (IntPtr) RT_MANIFEST, (IntPtr) ID, language);
            Require(resource != IntPtr.Zero);
            byte[] bytes = new byte[SizeofResource(module, resource)];
            Marshal.Copy(LockResource(LoadResource(module, resource)), bytes, 0, bytes.Length);
            manifest = Encoding.UTF8.GetString(bytes);
        } finally {
            FreeLibrary(module);
        }
        int place = manifest.IndexOf(before, StringComparison.Ordinal);
        if (place < 0) throw new InvalidOperationException("The manifest has no " + before + ": " + manifest);
        byte[] changed = Encoding.UTF8.GetBytes(manifest.Insert(place, added));
        IntPtr update = BeginUpdateResourceW(file, false);
        Require(update != IntPtr.Zero);
        Require(UpdateResourceW(update, (IntPtr) RT_MANIFEST, (IntPtr) ID, language, changed, (uint) changed.Length));
        Require(EndUpdateResourceW(update, false));
    }
}
'@

$file = Get-Item -LiteralPath $Exe
# jpackage leaves it read-only.
$file.IsReadOnly = $false
[ManifestEditor]::Insert($file.FullName, '</asmv3:windowsSettings>',
    '<activeCodePage xmlns="http://schemas.microsoft.com/SMI/2019/WindowsSettings">UTF-8</activeCodePage>')
