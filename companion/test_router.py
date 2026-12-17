import unittest
from unittest.mock import patch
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

    @patch('router.chat',side_effect=AssertionError('Familiar phrases must bypass the model'))
    def test_phrase_aliases_are_instant(self,chat):
        examples={
            'hey ultron highlight surrounding players':'highlight players',
            'Ultron, could you please show nearby players?':'highlight players',
            'turn on player highlighting':'highlight players',
            'activate player outlines':'highlight players',
            'outline all surrounding players':'highlight players',
            'turn off player highlighting':'hide players',
            'stop highlighting surrounding players':'hide players',
            'show nearby monsters':'highlight hostile mobs',
            'disable hostile mob tracking':'hide hostile mobs',
            'enable hazard warnings':'hazards on',
            'turn off hazard detection':'hazards off',
        }
        for text,command in examples.items():
            with self.subTest(text=text):self.assertEqual(route(text,'ollama','test'),command)

    def test_aliases_require_a_complete_request(self):
        for text in ('tell a joke about highlighting players','highlight players and delete files','could you explain player highlighting','do not highlight surrounding players'):
            self.assertIsNone(instant(text),text)
        self.assertEqual(instant('show players'),'show players')
if __name__=="__main__":unittest.main()
