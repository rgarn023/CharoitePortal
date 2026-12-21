import subprocess
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]

class V93Theme(unittest.TestCase):
    def test_theme_trace_from_galaxy(self):
        source=(ROOT/"WineActivity.java").read_text()
        method=source[source.index("private static String themeEvidence93"):source.index("private static String report93")]
        java="""import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
class Probe {
""" + method + """
    public static void main(String[] args) throws Exception {
        File f=new File(args[0]);
        for(String[] pair:new String[][]{
            {"00a4:err:module:DelayLoadFailureHook failed to delay load uxtheme.dll.GetWindowTheme","load or API failure"},
            {"wine: Call to unimplemented function uxtheme.dll.GetWindowTheme, aborting","load or API failure"},
            {"00a4:trace:loaddll:build_module Loaded uxtheme.dll","loaded"},
            {"00a4:trace:loaddll:build_module Loaded uxtheme.dll\\n00a4:warn:module:load_dll Failed to load module uxtheme.dll","load or API failure"},
            {"CHAROITE_WINE29_V46_ISOLATED_JNI_EXIT","not observed"}}) {
            Files.writeString(f.toPath(),pair[0]);
            if(!pair[1].equals(themeEvidence93(f)))throw new AssertionError(pair[0]);
        }
    }
}
"""
        with tempfile.TemporaryDirectory() as d:
            file=Path(d)/"Probe.java"
            file.write_text(java)
            subprocess.run(["java","-XX:-UsePerfData",str(file),str(Path(d)/"log")],check=True)

    def test_icon(self):
        rx=(ROOT/"CharoiteNextInstallStatusReceiver.java").read_text()
        self.assertEqual(rx.count(".setSmallIcon(com.winlator.R.drawable.ic_charoite_status)"),2)
        self.assertNotIn("stat_sys_download",rx)
        vector=ET.parse(ROOT/"ic_charoite_status.xml").getroot()
        a="{http://schemas.android.com/apk/res/android}"
        self.assertEqual(vector.attrib[a+"width"],"24dp")
        self.assertEqual(vector.find("path").attrib[a+"fillColor"],"#FFFFFFFF")
        self.assertIn("res/drawable/ic_charoite_status.xml",(ROOT/"prepare_next.py").read_text())

    def test_theme_isolation(self):
        java=(ROOT/"CharoiteWine29V28FocusedInfProbe.java").read_text()
        body=java[java.index("boolean controls93="):java.index("String executable = \"x64-input.exe\"")]
        for key in ("charoite-next-gui-v93-11","charoite-next-gui-v93-12","uxtheme.dll","msimg32.dll",
                    "tahoma.ttf","tahomabd.ttf","marlett.ttf","LiberationSans-Regular.ttf","LiberationSans-Bold.ttf",
                    "verifyX64Asset(sums,dll,image)","verifyX64Asset(sums,font,image)","drive_c/windows/fonts/"):
            self.assertIn(key,body)
        self.assertNotIn("getExternalStorage",body)
