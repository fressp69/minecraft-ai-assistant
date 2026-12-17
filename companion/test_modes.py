import json
import unittest
from unittest.mock import patch
from conversation import respond

class ModeTests(unittest.TestCase):
    @patch('conversation.chat',side_effect=AssertionError('Aware banter must not invoke the model'))
    def test_aware_ignores_casual_talk(self,chat):
        for text in ('tell me a joke','Do you think Z4 would quick drop?','How do I craft a grindstone?','show me a funny story'):
            self.assertEqual(respond(text,[],'ollama','test','aware'),{'answer':'','wiki':'','offer':'','command':''})

    @patch('conversation.chat',side_effect=AssertionError('Exact commands do not need a model'))
    def test_aware_direct_feature_command(self,chat):
        for text,command in [('hazards on','hazards on'),('hey ultron highlight surrounding players','highlight players'),('activate player outlines','highlight players')]:
            self.assertEqual(respond(text,[],'ollama','test','aware')['command'],command)

    @patch('conversation.chat',side_effect=AssertionError('Casual commands must not invoke a model'))
    def test_casual_cannot_execute_explicit_actions(self,chat):
        for text in ('hazards on','Add Z4 to our allies list','locate biome cherry grove','highlight players','hey ultron highlight surrounding players','activate player outlines'):
            result=respond(text,[],'ollama','test','casual')
            self.assertFalse(result['command']);self.assertFalse(result['offer'])

    @patch('conversation.chat')
    def test_casual_discards_injected_actions_and_offers(self,chat):
        chat.return_value=json.dumps({'answer':'Gravity might win.','command':'highlight players','offer':'locate biome cherry grove','wiki':''})
        result=respond('Tell me a joke',[],'ollama','test','casual')
        self.assertEqual(result['answer'],'Gravity might win.')
        self.assertEqual(result['command'],'');self.assertEqual(result['offer'],'')
        self.assertIn('CASUAL MODE',chat.call_args.args[0][0]['content'])

    def test_casual_keeps_verified_recipe_help(self):
        result=respond('How do I craft a grindstone?',[],mode='casual')
        self.assertIn('stone slab',result['answer']);self.assertFalse(result['command'])

    @patch('conversation.chat',side_effect=AssertionError('Feature aliases must bypass conversation'))
    def test_screenshot_requests_respect_modes(self,chat):
        for text,command in [('highlight surrounding players quick!','highlight players'),('track nearby entities and players quick','highlight all entities')]:
            self.assertEqual(respond(text,[],'ollama','test','aware')['command'],command)
            casual=respond(text,[],'ollama','test','casual')
            self.assertFalse(casual['command']);self.assertFalse(casual['offer'])

if __name__=='__main__':unittest.main()
