"""Real loopback HTTP checks, without audio packages or external model access."""
import http.server
import json
import threading
import unittest
import urllib.error
import urllib.request
from unittest.mock import patch
import assistant

class BridgeTests(unittest.TestCase):
    def setUp(self):
        self.token=patch.object(assistant,"TOKEN","test-token-for-local-regression")
        self.token.start()
        self.server=http.server.ThreadingHTTPServer(("127.0.0.1",0),assistant.Handler)
        self.thread=threading.Thread(target=self.server.serve_forever,daemon=True)
        self.thread.start()
        self.base="http://127.0.0.1:"+str(self.server.server_port)

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()
        self.token.stop()

    def test_unauthenticated_health_rejected(self):
        with self.assertRaises(urllib.error.HTTPError) as exc:urllib.request.urlopen(self.base+"/health")
        self.assertEqual(exc.exception.code,403)
        exc.exception.close()

    def test_authenticated_text_chat_without_voice_dependencies(self):
        request=urllib.request.Request(self.base+"/chat",data=json.dumps({"text":"Locate the nearest ancient city.","history":[]}).encode(),headers={"Authorization":"Bearer "+assistant.TOKEN,"Content-Type":"application/json"})
        with urllib.request.urlopen(request) as response:obj=json.load(response)
        self.assertEqual(obj["command"],"locate structure ancient city")
        self.assertEqual(obj["answer"],"")

    def test_http_casual_cannot_change_features(self):
        request=urllib.request.Request(self.base+"/chat",data=json.dumps({"text":"highlight players","history":[],"mode":"casual"}).encode(),headers={"Authorization":"Bearer "+assistant.TOKEN,"Content-Type":"application/json"})
        with urllib.request.urlopen(request) as response:obj=json.load(response)
        self.assertEqual(obj["command"],"");self.assertEqual(obj["offer"],"")

    def test_ack_releases_ignored_voice_request_without_speech(self):
        assistant.PENDING.set()
        request=urllib.request.Request(self.base+"/ack",data=b'{}',headers={"Authorization":"Bearer "+assistant.TOKEN,"Content-Type":"application/json"})
        with urllib.request.urlopen(request) as response:self.assertEqual(response.status,200)
        self.assertFalse(assistant.PENDING.is_set())

    def test_screenshot_group_phrase_over_http(self):
        for mode,command in [('aware','highlight all entities'),('casual','')]:
            request=urllib.request.Request(self.base+'/chat',data=json.dumps({'text':'track nearby entities and players quick','history':[],'mode':mode}).encode(),headers={'Authorization':'Bearer '+assistant.TOKEN,'Content-Type':'application/json'})
            with urllib.request.urlopen(request) as response:obj=json.load(response)
            self.assertEqual(obj['command'],command)
            self.assertEqual(obj['offer'],'')

    def test_passive_alert_preserves_pending_command_and_confirmation(self):
        assistant.PENDING.set()
        with patch.object(assistant,'FOLLOWUP_UNTIL',12345):
            request=urllib.request.Request(self.base+'/alert',data=json.dumps({'text':'Ally Test, 30 blocks ahead.'}).encode(),headers={'Authorization':'Bearer '+assistant.TOKEN,'Content-Type':'application/json'})
            with urllib.request.urlopen(request) as response:self.assertEqual(response.status,200)
            self.assertTrue(assistant.PENDING.is_set())
            self.assertEqual(assistant.FOLLOWUP_UNTIL,12345)
            self.assertEqual(assistant.REPLIES.get_nowait(),'Ally Test, 30 blocks ahead.')
        assistant.PENDING.clear()

if __name__=="__main__":unittest.main()
