"""Small importer regression tests. Run with python -B scripts/test_materials.py."""
import unittest
from plush_model_repairs import split_materials


class MaterialTests(unittest.TestCase):
    def setUp(self):
        self.model = {
            'textures': {'a':'fabric', 'b':'glass', 'c':'unused'},
            'elements': [{'from':[0,0,0], 'to':[3,4,5], 'rotation':{'angle':22.5},
                          'faces':{'east':{'texture':'#a'}, 'up':{'texture':'#b','uv':[0,0,4,5]}}}]
        }

    def test_plain_model(self):
        self.assertEqual(split_materials(self.model, {}), {'cutout':self.model['elements']})

    def test_mixed_faces(self):
        result = split_materials(self.model, {'translucent':['#b']})
        for layer, side in [('cutout','east'),('translucent','up')]:
            element = self.model['elements'][0]
            self.assertEqual(result[layer], [dict(element, faces={side:element['faces'][side]})])
        self.assertEqual(len(self.model['elements'][0]['faces']),2)

    def test_invalid(self):
        for slots in ([], ['#a','#a'], ['#c'], ['#unknown'], ['#a','#b']):
            with self.subTest(slots=slots), self.assertRaises(ValueError):
                split_materials(self.model, {'translucent':slots})
        with self.assertRaises(ValueError):
            split_materials(self.model, {'typo':['#b']})


if __name__ == '__main__':
    unittest.main()
