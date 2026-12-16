import unittest
from unittest.mock import patch
from recipes import answer,DATA,INDEX
from conversation import respond

class RecipeTests(unittest.TestCase):
    def test_version_and_provenance(self):
        self.assertEqual(DATA['minecraft_version'],'1.21.11')
        self.assertEqual(DATA['client_sha1'],'ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd')
        self.assertEqual(len(DATA['recipes']),1470)

    @patch('conversation.chat',side_effect=AssertionError('Recipes must bypass inference'))
    def test_grindstone_even_with_model_connected(self,chat):
        r=respond('Ultron, how do I craft a grindstone?',[],'ollama','qwen2.5:3b')
        self.assertIn('Stick | Stone slab | Stick',r['answer'])
        self.assertIn('Any planks | Empty | Any planks',r['answer'])
        self.assertIn('Bottom: Empty | Empty | Empty',r['answer'])

    def test_piston_and_shield_use_distinct_patterns(self):
        piston=answer('How do I craft a piston?')['answer']
        self.assertIn('Top: Any planks | Any planks | Any planks',piston)
        self.assertIn('Middle: Cobblestone | Iron ingot | Cobblestone',piston)
        self.assertIn('Bottom: Cobblestone | Redstone | Cobblestone',piston)
        shield=answer('Recipe for a shield')['answer']
        self.assertIn('Top: Any wooden tool materials | Iron ingot | Any wooden tool materials',shield)

    def test_shapeless_and_furnace(self):
        self.assertIn('Shapeless:',answer('How do I make a fire charge?')['answer'])
        self.assertIn('Furnace:',answer('How do I make glass?')['answer'])

    def test_no_guess_for_unknown_item(self):
        self.assertIn("won't guess",answer('How do I craft a netherite elytra?')['answer'])

    def test_general_questions_still_reach_conversation(self):
        self.assertIsNone(answer('How do I make an iron farm?'))
        self.assertIsNone(answer('Do you think Z4 would quick drop?'))

    def test_every_supported_recipe_renders(self):
        for item in INDEX:
            with self.subTest(item=item):
                reply=answer('recipe for '+item)
                self.assertIn('vanilla Java 1.21.11',reply['answer'])
                self.assertLessEqual(len(reply['answer']),1800)

if __name__=='__main__':unittest.main()
