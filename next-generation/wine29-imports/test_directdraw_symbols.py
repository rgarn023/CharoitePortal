import unittest
import struct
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

    def test_apiset_exact_alias_default_and_missing(self):
        schema = {"api-ms-test": {"": "default.dll", "parent.dll": "special.dll"}}
        images = {"default.dll": pe({"f": None}), "special.dll": pe({"f": None})}
        self.assertEqual(audit.resolve(images, "api-ms-test.dll", "f", schema, "parent.dll")[0][-1],
                         ("special.dll", "f"))
        self.assertEqual(audit.resolve(images, "api-ms-test.dll", "f", schema, "other.dll")[0][-1],
                         ("default.dll", "f"))
        self.assertEqual(audit.resolve(images, "api-ms-unknown.dll", "f", schema)[1],
                         "API-set mapping missing")

    def test_bounded_apiset_binary(self):
        name, host = "api-ms-test".encode("utf-16-le"), "ucrtbase.dll".encode("utf-16-le")
        no, ho = 72, 72 + len(name)
        blob = (struct.pack("<7I", 6, ho + len(host), 0, 1, 28, 0, 0)
                + struct.pack("<6I", 0, no, len(name), len(name), 52, 1)
                + struct.pack("<5I", 0, 0, 0, ho, len(host)) + name + host)
        self.assertEqual(audit.parse_apiset_blob(blob), {"api-ms-test": {"": "ucrtbase.dll"}})
        with self.assertRaises(ValueError):
            audit.parse_apiset_blob(blob[:-2])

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
