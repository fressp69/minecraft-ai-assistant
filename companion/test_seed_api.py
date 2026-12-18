import json,struct,zlib,unittest,http.server,threading,urllib.request
from unittest.mock import patch
import seed_api

class SeedApiTests(unittest.TestCase):
    def test_trial_chamber_alias_and_large_seed_stay_exact(self):
        spec={'kind':'structure','name':'minecraft:trial_chamber','dimension':'minecraft:overworld','seed':'9007199254740993','x':0,'z':0}
        with patch('seed_api.request',return_value={'results':[{'x':232,'z':88}]} ) as request:
            result=seed_api.locate(spec)
            self.assertIn('232, 88',result)
            self.assertEqual(request.call_args.args[0],'/GetStructures/java')
            self.assertEqual(request.call_args.args[1]['seed'],'9007199254740993')
            self.assertEqual(request.call_args.args[1]['types'],'24')
            self.assertEqual(request.call_args.args[1]['version'],'1.21.9')
    def test_biome_grid_is_indexed_by_actual_biome_ids(self):
        data=seed_api.indexed_png(['B1','2E'])
        self.assertEqual(data[:8],b'\x89PNG\r\n\x1a\n')
        cursor=8;raw=None
        while cursor<len(data):
            size=struct.unpack('>I',data[cursor:cursor+4])[0];kind=data[cursor+4:cursor+8];body=data[cursor+8:cursor+8+size]
            if kind==b'IHDR':self.assertEqual(struct.unpack('>IIBBBBB',body),(2,2,8,3,0,0,0))
            if kind==b'IDAT':raw=zlib.decompress(body)
            cursor+=size+12
        self.assertEqual(raw,bytes([0,1,185,0,186,4]))
    def test_surface_biome_result_has_the_sample_position(self):
        rows=['E'*100 for _ in range(100)];rows[50]=rows[50][:51]+'1'+rows[50][52:]
        with patch('seed_api.biome_grid',return_value=rows):
            result=seed_api.locate({'kind':'biome','name':'cherry_grove','seed':0,'x':100,'z':200,'dimension':'minecraft:overworld'})
        self.assertIn('116, 200',result);self.assertIn('Sampled',result)
    def test_unsupported_targets_never_fall_back_to_a_server(self):
        with patch('seed_api.request',side_effect=AssertionError('Unsupported query must not call API')):
            spec={'kind':'structure','name':'stronghold','seed':0,'x':0,'z':0,'dimension':'minecraft:overworld'}
            self.assertIn('does not expose',seed_api.locate(spec))
            spec.update(kind='biome',name='deep_dark')
            self.assertIn('unavailable',seed_api.locate(spec))
    def test_bad_api_data_and_search_parameters_are_rejected(self):
        with self.assertRaises(ValueError):seed_api.structures({'seed':2**64})
        with self.assertRaises(ValueError):seed_api.structures({'types':'25'})
        with patch('seed_api.request',return_value=['?']):
            with self.assertRaises(ValueError):seed_api.biome_grid({'size':1})
    def test_existing_java_http_routes_receive_json_and_indexed_png(self):
        server=http.server.ThreadingHTTPServer(('127.0.0.1',0),seed_api.Bridge)
        thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
        base='http://127.0.0.1:'+str(server.server_port)
        try:
            with patch('seed_api.structures',return_value={'results':[{'x':1,'z':2}]}):
                with urllib.request.urlopen(base+'/GetStructures/java?seed=0') as response:self.assertEqual(json.load(response)['results'][0]['x'],1)
            with patch('seed_api.biome_grid',return_value=['B']):
                with urllib.request.urlopen(base+'/GetBiomes?seed=0&size=1') as response:
                    self.assertEqual(response.headers['Content-Type'],'image/png');self.assertTrue(response.read().startswith(b'\x89PNG'))
        finally:server.shutdown();server.server_close();thread.join()

if __name__=='__main__':unittest.main()
