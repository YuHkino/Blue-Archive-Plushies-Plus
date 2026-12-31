import unittest
from java_source import method, span


class JavaSourceTests(unittest.TestCase):
    def test_layout_and_literals(self):
        code = '// void f() {}\n@Override\n public void f ( ) { String s = "}"; /* } */ if(x){g();} } void next(){}'
        self.assertEqual(method(code,'@Override public void f('),code[code.index('@Override'):code.index(' void next')])
        with self.assertRaises(ValueError):
            span(code,'String s = " } ";')

    def test_perf_anchors(self):
        for code in ('','f(); f();'):
            with self.assertRaises(ValueError):
                span(code,'f();',unique=True)
