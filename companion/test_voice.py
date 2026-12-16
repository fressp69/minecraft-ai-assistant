import unittest
from assistant import sentences
class VoiceTests(unittest.TestCase):
    def test_sentence_boundaries(self):
        self.assertEqual(sentences("Distance 2.5 blocks. Look north."),["Distance 2.5 blocks.","Look north."])
    def test_empty(self):
        self.assertEqual(sentences(" "),[])
if __name__=="__main__":unittest.main()
