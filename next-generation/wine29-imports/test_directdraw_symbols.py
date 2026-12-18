import unittest
import directdraw_symbols as audit


def pe(exports=None, ordinary=(), delayed=()):
    return {"exports": exports or {}, "ordinary": ordinary, "delayed": delayed}


class SymbolTests(unittest.TestCase):
    def test_case_sensitive_export_name_and_ordinal_forwarder(self):
        images = {"a.dll": pe({"Name": "B.#12"}), "b.dll": pe({"#12": None})}
        self.assertEqual(audit.resolve(images, "a.dll", "Name"),
                         ([("a.dll", "Name"), ("b.dll", "#12")], None))
        self.assertEqual(audit.resolve(images, "a.dll", "name")[1], "missing export")

    def test_cycle_and_missing_module(self):
        images = {"a.dll": pe({"f": "a.f", "g": "external.Func"})}
        self.assertEqual(audit.resolve(images, "a.dll", "f")[1], "forwarder cycle")
        self.assertEqual(audit.resolve(images, "a.dll", "g")[1], "missing module")

    def test_transitive_provider_and_forwarder_walk(self):
        images = {"a.dll": pe(ordinary=[("b.dll", "f")], delayed=[("optional.dll", "h")]),
                  "b.dll": pe({"f": "c.g"}), "c.dll": pe({"g": None}, [("d.dll", "missing")]),
                  "d.dll": pe({"other": None}), "unrelated.dll": pe()}
        result = audit.audit_graph(images, ["a.dll"])
        self.assertEqual(result["reached_modules"], ["a.dll", "b.dll", "c.dll", "d.dll"])
        self.assertEqual(result["ordinary_symbol_references"], 2)
        self.assertEqual(result["ordinary_forwarded_references"], 1)
        self.assertEqual(result["ordinary_unresolved"][0]["owner"], "c.dll")
        self.assertEqual(result["delay_unresolved"][0]["module"], "optional.dll")


if __name__ == "__main__":
    unittest.main()
