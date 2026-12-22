"""Exercise desktop bounds and the separation between desktop and phone layouts."""
from pathlib import Path
import tempfile
import subprocess
import unittest

ROOT=Path(__file__).resolve().parents[1]
SOURCE=(ROOT/'CharoiteDesktop.java').read_text()
PREP=(ROOT/'prepare_next.py').read_text()

class DesktopWindow(unittest.TestCase):
    def test_geometry(self):
        bounds=SOURCE[SOURCE.index('    static final class Bounds'):SOURCE.index('    private final Activity')]
        with tempfile.TemporaryDirectory() as tmp:
            source=Path(tmp)/'Check.java'
            source.write_text('class Check {'+bounds+"""
            public static void main(String[] args){
                for(int w:new int[]{240,440,720,1920,3840})for(int h:new int[]{180,320,1080,2160}){
                    Bounds b=new Bounds();
                    b.fit(w,h,440,310,1000,740);
                    if(b.w>w || b.h>h || b.x<0 || b.y<0)throw new AssertionError("initial");
                    for(int n:new int[]{-400,0,120,720,6000}){
                        b.x=n;b.y=n;b.w=n;b.h=n;
                        b.fit(w,h,440,310,1000,740);
                        if(b.w<Math.min(w,440)||b.h<Math.min(h,310)||b.x<0||b.y<0||b.w+b.x>w||b.h+b.y>h)
                            throw new AssertionError("outside");
                    }
                }
            }
            }""")
            subprocess.run(['java',str(source)],check=True,timeout=40)

    def test_workspace(self):
        for token in ('if(dexDesktop)', 'dexWindow.settings(systemScreen','{nextUpdatesAction}',
                      'mainParams.width=-1','"meteorite_horizon"','if (dexDesktop) rootLayout.addView(dexTaskbar());',
                      'else rootLayout.addView(pageTabs','dexWorkspace.addView(dexPortal','dexWorkspace.addView(dexSurface'):
            self.assertIn(token,PREP)
        for token in ('drag(title,false)','drag(grip,true)','panel.setVisibility(View.GONE)',
                      'box.maximized=!box.maximized','scroll.scrollTo(0,0)','host.addOnLayoutChangeListener'):
            self.assertIn(token,SOURCE)
        for token in ('startActivity','PackageInstaller','finishAffinity','moveTaskToBack','setLaunchDisplayId'):
            self.assertNotIn(token,SOURCE)
        self.assertIn('dexPortal=portalWallpaper();',PREP)
        self.assertIn('View portalPreview=portalWallpaper();',PREP)
        self.assertIn('art.setScaleType(ImageView.ScaleType.CENTER_CROP)',PREP)
        self.assertIn('portalPreview.setScaleType(ImageView.ScaleType.FIT_CENTER)',PREP)
        self.assertIn('res/drawable-nodpi/meteorite_horizon.webp',PREP)
        self.assertEqual((ROOT/'meteorite_horizon.webp').read_bytes()[8:12],b'WEBP')

    def test_desktop_shortcuts(self):
        surface=PREP[PREP.index('private String dexPinKey'):PREP.index('private void showDexSurface')]
        self.assertIn('java.util.Collections.emptySet()',surface)
        self.assertIn('CharoiteEnvironments.activeId(this)',surface)
        self.assertIn('game.optBoolean("installer")',surface)
        self.assertIn('pins.remove(key)',surface)
        self.assertIn('launchGame(path,false)',surface)
        self.assertNotIn('CharoiteGameLibrary.remove',surface)
        self.assertNotIn('.delete(',surface)
        self.assertIn('menu.getMenu().add(1,100,100,"Manage shortcuts…")',PREP)
        self.assertEqual(PREP.count('=dexBarButton('),1)
        self.assertNotIn('"dex_shortcuts"',PREP)
