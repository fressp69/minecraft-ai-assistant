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
        self.assertEqual(r['answer'],"It's 2 sticks, 1 stone slab, and 2 wooden planks.")

    def test_piston_and_shield_use_distinct_patterns(self):
        piston=answer('How do I craft a piston?')['answer']
        self.assertEqual(piston,"It's 3 wooden planks, 4 cobblestone, 1 iron ingot, and 1 redstone dust.")
        shield=answer('Recipe for a shield')['answer']
        self.assertEqual(shield,"It's 6 wooden planks and 1 iron ingot.")

    def test_shapeless_and_furnace(self):
        fire=answer('How do I make a fire charge?')['answer']
        self.assertIn('1 (coal or charcoal)',fire)
        self.assertIn('Makes 3 fire charges.',fire)
        self.assertEqual(answer('How do I make glass?')['answer'],"It's 1 (sand or red sand). Use a furnace.")

    def test_batch_count_is_distinct_from_ingredient_counts(self):
        self.assertEqual(answer('recipe for torch')['answer'],"It's 1 (coal or charcoal) and 1 stick. Makes 4 torches.")

    def test_no_guess_for_unknown_item(self):
        self.assertIn("won't guess",answer('How do I craft a netherite elytra?')['answer'])

    def test_general_questions_still_reach_conversation(self):
        self.assertIsNone(answer('How do I make an iron farm?'))
        self.assertIsNone(answer('Do you think Z4 would quick drop?'))

    def test_every_supported_recipe_renders(self):
        for item in INDEX:
            with self.subTest(item=item):
                reply=answer('recipe for '+item)
                self.assertTrue(reply['answer'].startswith("It's "))
                self.assertNotIn('|',reply['answer'])
                self.assertNotIn('\n',reply['answer'])
                self.assertLessEqual(len(reply['answer']),1800)

if __name__=='__main__':unittest.main()
