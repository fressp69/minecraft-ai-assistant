import unittest
from conversation import respond,result
class ConversationTests(unittest.TestCase):
    def test_grindstone(self):
        r=respond("how do I craft a grindstone?",[])
        self.assertIn("Stick | Stone slab | Stick",r["answer"])
        self.assertEqual(r["wiki"],"Grindstone")
        self.assertFalse(r["command"])
    def test_action(self):
        self.assertEqual(respond("locate biome cherry grove",[])["command"],"locate biome cherry grove")
    def test_offer(self):
        self.assertFalse(result("hi",offer="run shell")["offer"])
        self.assertFalse(result("hi",wiki="https://example.com")["wiki"])
if __name__=="__main__":unittest.main()
