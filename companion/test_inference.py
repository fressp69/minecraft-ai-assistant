import io
import json
import unittest
import urllib.error
from unittest.mock import patch
from inference import chat, models, InferenceError
from conversation import respond
from router import route

class InferenceTests(unittest.TestCase):
    @patch("inference.urllib.request.urlopen")
    def test_local_schema_and_bounds(self, call):
        call.return_value=io.BytesIO(b'{"message":{"content":"{}"}}')
        chat([],"ollama","qwen3.5:2b",{"type":"object"})
        payload=json.loads(call.call_args.args[0].data)
        self.assertEqual(payload["format"],{"type":"object"})
        self.assertEqual(payload["options"]["num_ctx"],4096)
        self.assertFalse(payload["think"])
        self.assertFalse(payload["stream"])

    @patch("inference.urllib.request.urlopen")
    def test_cloud_omits_unsupported_schema(self, call):
        call.return_value=io.BytesIO(b'{"message":{"content":"{}"}}')
        chat([],"ollama","gpt-oss:20b-cloud",{"type":"object"})
        payload=json.loads(call.call_args.args[0].data)
        self.assertNotIn("format",payload)
        self.assertNotIn("num_ctx",payload["options"])

    @patch("inference.urllib.request.urlopen")
    def test_missing_model_and_usage_limit(self, call):
        for code, expected in ((404,"Model unavailable"),(429,"usage limit"),(401,"signin")):
            call.side_effect=urllib.error.HTTPError("http://localhost",code,"",{},None)
            with self.assertRaisesRegex(InferenceError,expected):chat([],"ollama","missing")

    @patch("inference.urllib.request.urlopen")
    def test_model_list(self, call):
        call.return_value=io.BytesIO(b'{"models":[{"name":"qwen3.5:2b"},{"name":"qwen3.5:2b"}]}')
        self.assertEqual(models(),["qwen3.5:2b"])

    @patch("conversation.chat")
    def test_malformed_output_and_fabricated_results(self, call):
        for content in ('[]','{"answer":123}','broken'):
            call.return_value=content
            self.assertFalse(respond("Tell me something",[],"ollama","test")["command"])
        call.return_value=json.dumps({"answer":"I found it at X: 123, Y: -40, Z: 456"})
        r=respond("Where is it?",[],"ollama","test")
        self.assertNotIn("123",r["answer"])

    @patch("conversation.chat")
    def test_history_and_offer(self, call):
        call.return_value=json.dumps({"answer":"Cherry groves are mountain biomes.","offer":"locate biome cherry grove"})
        r=respond("What about a cherry grove?",[{"role":"user","content":"Ancient city?"}],"ollama","test")
        self.assertEqual(r["offer"],"locate biome cherry grove")
        self.assertEqual(call.call_args.args[0][1]["content"],"Ancient city?")

    @patch("router.chat")
    def test_invented_confirmation_identity(self, call):
        call.return_value='{"command":"confirm Z4"}'
        self.assertEqual(route("confirm someone","ollama","test"),"confirm someone")

    def test_representative_commands_bypass_model(self):
        self.assertEqual(respond("Locate the nearest ancient city.",[])["command"],"locate structure ancient city")
        self.assertEqual(respond("Add Z4 to our allies list.",[])["command"],"Add Z4 to our allies list")

    @patch("conversation.chat")
    def test_explanation_imperative_does_not_highlight_players(self, call):
        call.return_value=json.dumps({"answer":"Villagers summon golems.","command":"highlight players"})
        self.assertFalse(respond("Show me how an iron farm works",[],"ollama","test")["command"])

    @patch("conversation.chat")
    def test_model_cannot_substitute_locator_target(self, call):
        call.return_value=json.dumps({"answer":"I can search.","command":"locate structure woodland mansion"})
        self.assertFalse(respond("Find a desert temple",[],"ollama","test")["command"])

if __name__=="__main__":unittest.main()
