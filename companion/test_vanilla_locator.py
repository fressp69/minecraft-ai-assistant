import unittest
from vanilla_locator import unpack_index,chunk_blocks,identifier,outside_distance_sq
class VanillaTests(unittest.TestCase):
    def test_padded_palette(self):
        self.assertEqual(unpack_index([15 << 60,3],15,4),15)
        self.assertEqual(unpack_index([15 << 60,3],16,4),3)
    def test_single_palette(self):
        root={"sections":[{"Y":-1,"block_states":{"palette":[{"Name":"minecraft:stone"}]}}]}
        p,n=chunk_blocks(root,"minecraft:stone",-1,-1,-1,-1,-1)
        self.assertEqual(p,(0,-1,-1,-1))
        self.assertEqual(n,4096)
    def test_search_boundary(self):
        self.assertEqual(outside_distance_sq(0,0,0,0,0),1)
        self.assertEqual(outside_distance_sq(-1,-1,1,-1,-1),17**2)
    def test_identifier(self):
        self.assertEqual(identifier("Village","structure"),"#minecraft:village")
        with self.assertRaises(ValueError):identifier("stone;stop","block")
if __name__=="__main__":unittest.main()
