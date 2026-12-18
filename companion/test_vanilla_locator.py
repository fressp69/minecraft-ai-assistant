import unittest
import tempfile,json,pathlib,os
from unittest.mock import patch
from vanilla_locator import runtime_settings
from vanilla_locator import unpack_index,chunk_blocks,identifier,outside_distance_sq
class VanillaTests(unittest.TestCase):
    def test_local_runtime_settings_and_explicit_eula(self):
        with tempfile.TemporaryDirectory() as directory,patch.dict(os.environ,{},clear=True):
            path=pathlib.Path(directory)/'vanilla-locator.json'
            with patch('vanilla_locator.SETTINGS_PATH',path):
                self.assertFalse(runtime_settings()['acceptEula'])
                path.write_text(json.dumps({'serverJar':'server.jar','javaExecutable':'jdk21/java.exe','acceptEula':True,'maxHeapMb':1536}),encoding='utf-8')
                settings=runtime_settings()
                self.assertTrue(settings['acceptEula']);self.assertEqual(settings['javaExecutable'],'jdk21/java.exe');self.assertEqual(settings['maxHeapMb'],1536)
                with patch.dict(os.environ,{'SMP_ACCEPT_EULA':'false'}):self.assertFalse(runtime_settings()['acceptEula'])
                path.write_text('{"acceptEula":"true"}',encoding='utf-8')
                self.assertFalse(runtime_settings()['acceptEula'])
                path.write_text('{"maxHeapMb":128}',encoding='utf-8')
                with self.assertRaises(ValueError):runtime_settings()
    def test_padded_palette(self):
        self.assertEqual(unpack_index([15 << 60,3],15,4),15)
        self.assertEqual(unpack_index([15 << 60,3],16,4),3)
    def test_single_palette(self):
        root={"sections":[{"Y":-1,"block_states":{"palette":[{"Name":"minecraft:stone"}]}}]}
        p,n=chunk_blocks(root,"minecraft:stone",-1,-1,-1,-1,-1)
        self.assertEqual(p,(0,-1,-1,-1))
        self.assertEqual(n,4096)
    def test_search_boundary(self):
        self.assertEqual(outside_distance_sq(0,0,0,0,0),1)
        self.assertEqual(outside_distance_sq(-1,-1,1,-1,-1),17**2)
    def test_identifier(self):
        self.assertEqual(identifier("Village","structure"),"#minecraft:village")
        with self.assertRaises(ValueError):identifier("stone;stop","block")
if __name__=="__main__":unittest.main()
