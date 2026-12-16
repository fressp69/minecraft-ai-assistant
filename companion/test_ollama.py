import unittest,json,io
from unittest.mock import patch
from conversation import respond,parse_response,completion
def reply(content):
    body = dict(message=dict(content=content))
    return io.BytesIO(json.dumps(body).encode())
class OllamaTests(unittest.TestCase):
    @patch("conversation.urllib.request.urlopen")
    def test_local_schema(self,request):
        request.return_value=reply(json.dumps(dict(answer="Hello",wiki="",offer="",command="")))
        self.assertEqual(respond("hello",[],"ollama","qwen3:4b")["answer"],"Hello")
        req=request.call_args.args[0]
        body=json.loads(req.data)
        self.assertIn("format",body)
        self.assertFalse(body["think"])
        self.assertTrue(req.full_url.endswith("/api/chat"))
    @patch("conversation.urllib.request.urlopen")
    def test_cloud_no_schema(self,request):
        request.return_value=reply("{}")
        completion([],"ollama","gemma4:31b-cloud")
        self.assertNotIn("format",json.loads(request.call_args.args[0].data))
    def test_invalid_and_fenced(self):
        with self.assertRaises(ValueError):parse_response('{"answer":42}')
        self.assertEqual(parse_response(chr(96)*3+'json\n'+json.dumps(dict(answer="ok",wiki="",offer="",command=""))+'\n'+chr(96)*3)["answer"],"ok")
    @patch("conversation.urllib.request.urlopen",side_effect=OSError)
    def test_offline(self,_):
        self.assertIn("couldn't respond",respond("hello",[],"ollama","test")["answer"])
    @patch("conversation.urllib.request.urlopen")
    def test_banter_cannot_execute(self,request):
        request.return_value=reply(json.dumps(dict(answer="Perhaps.",wiki="",offer="",command="highlight players")))
        self.assertFalse(respond("Do you think Z4 would quick drop?",[],"ollama","test")["command"])
if __name__=="__main__":unittest.main()
