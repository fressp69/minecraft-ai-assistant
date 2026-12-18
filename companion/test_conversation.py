import unittest
from conversation import respond,result
from unittest.mock import patch
import json,io
class ConversationTests(unittest.TestCase):
    @patch('conversation.chat',side_effect=AssertionError('Known iron farm explanation must bypass inference'))
    def test_basic_iron_farm_is_grounded(self,chat):
        r=respond('Ultron, how does an iron farm work?',[],'ollama','qwen2.5:3b')
        self.assertIn('villagers',r['answer'])
        self.assertIn('iron golems',r['answer'])
        self.assertFalse(r['command'])
    def test_grindstone(self):
        r=respond("how do I craft a grindstone?",[])
        self.assertEqual(r["answer"],"It's 2 sticks, 1 stone slab, and 2 wooden planks.")
        self.assertEqual(r["wiki"],"Grindstone")
        self.assertFalse(r["command"])
    def test_action(self):
        self.assertEqual(respond("locate biome cherry grove",[])["command"],"locate biome cherry grove")
    @patch("inference.urllib.request.urlopen")
    def test_banter_does_not_execute(self,open_url):
        payload={"message":{"content":json.dumps({"answer":"Only if gravity gets involved.","command":"highlight players","wiki":"","offer":""})}}
        open_url.return_value=io.BytesIO(json.dumps(payload).encode())
        r=respond("Would z4 quick drop?",[],"ollama","test")
        self.assertEqual(r["answer"],"Only if gravity gets involved.")
        self.assertFalse(r["command"])
    def test_offer(self):
        self.assertFalse(result("hi",offer="run shell")["offer"])
        self.assertFalse(result("hi",wiki="https://example.com")["wiki"])
if __name__=="__main__":unittest.main()
