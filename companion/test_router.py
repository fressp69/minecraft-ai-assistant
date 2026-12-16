import unittest
from router import instant, valid, route
class RouterTests(unittest.TestCase):
    def test_instant(self):
        self.assertEqual(instant("Turn on hazard detection!"),"hazards on")
        self.assertEqual(instant("Add z4 to our allies list"),"Add z4 to our allies list")
    def test_allowlist(self):
        self.assertTrue(valid("locate biome cherry grove"))
        self.assertFalse(valid("run arbitrary shell"))
        self.assertFalse(valid("highlight block stone; shutdown"))
    def test_no_model(self):
        self.assertEqual(route("something else"),"something else")
if __name__=="__main__":unittest.main()
