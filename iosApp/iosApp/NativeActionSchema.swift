import Foundation
#if canImport(FoundationModels)
import FoundationModels
#endif

/// Both engines constrain decoding from the shared, allowlisted action schema.
enum NativeActionSchema {
    enum Failure: Error { case unsupportedSchema }

    static func grammar(json: String) throws -> String {
        var builder = GrammarBuilder()
        let rule = try builder.compile(object(json), name: "root")
        guard rule == "root" else { throw Failure.unsupportedSchema }
        return builder.rules.joined(separator: "\n") + "\n" + #"""
        ws ::= [ \t\n\r]*
        string ::= "\"" ([^"\\\x00-\x1F] | "\\" (["\\/bfnrt] | "u" [a-fA-F0-9] [a-fA-F0-9] [a-fA-F0-9] [a-fA-F0-9]))* "\""
        integer ::= "-"? ("0" | [1-9] [0-9]*)
        """#
    }

    #if canImport(FoundationModels)
    @available(iOS 26.0, *)
    static func foundation(json: String) throws -> GenerationSchema {
        var index = 0
        let root = try dynamic(object(json), name: "ActionEnvelope", index: &index)
        return try GenerationSchema(root: root, dependencies: [])
    }

    @available(iOS 26.0, *)
    private static func dynamic(_ schema: [String: Any], name: String, index: inout Int) throws -> DynamicGenerationSchema {
        index += 1
        let unique = name + String(index)
        if let choices = schema["oneOf"] as? [[String: Any]] {
            let types = try choices.map { try dynamic($0, name: name + "Choice", index: &index) }
            return DynamicGenerationSchema(name: unique, anyOf: types)
        }
        if let constant = schema["const"] as? String {
            return DynamicGenerationSchema(type: String.self, guides: [.constant(constant)])
        }
        if let constant = schema["const"] as? Int {
            return DynamicGenerationSchema(type: Int.self, guides: [.range(constant...constant)])
        }
        if let values = schema["enum"] as? [String] {
            return DynamicGenerationSchema(name: unique, anyOf: values)
        }
        switch schema["type"] as? String {
        case "object":
            guard schema["additionalProperties"] as? Bool == false,
                  let properties = schema["properties"] as? [String: [String: Any]],
                  let required = schema["required"] as? [String] else { throw Failure.unsupportedSchema }
            let values = try ordered(properties.keys).map { key in
                DynamicGenerationSchema.Property(
                    name: key,
                    schema: try dynamic(properties[key]!, name: key, index: &index),
                    isOptional: !required.contains(key)
                )
            }
            return DynamicGenerationSchema(name: unique, properties: values)
        case "string": return DynamicGenerationSchema(type: String.self)
        case "integer":
            if let minimum = schema["minimum"] as? Int, let maximum = schema["maximum"] as? Int, minimum <= maximum {
                return DynamicGenerationSchema(type: Int.self, guides: [.range(minimum...maximum)])
            }
            return DynamicGenerationSchema(type: Int.self)
        default: throw Failure.unsupportedSchema
        }
    }
    #endif

    private static func object(_ json: String) throws -> [String: Any] {
        guard json.utf8.count <= 65_536, let bytes = json.data(using: .utf8),
              let schema = try JSONSerialization.jsonObject(with: bytes) as? [String: Any] else { throw Failure.unsupportedSchema }
        return schema
    }

    private static func ordered<S: Sequence>(_ keys: S) -> [String] where S.Element == String {
        let leading = ["schemaVersion", "intent", "action", "type"]
        return keys.sorted { a, b in
            let rankA = leading.firstIndex(of: a) ?? leading.count
            let rankB = leading.firstIndex(of: b) ?? leading.count
            return rankA == rankB ? a < b : rankA < rankB
        }
    }

    private struct GrammarBuilder {
        var rules: [String] = []
        private var index = 0

        mutating func compile(_ schema: [String: Any], name: String) throws -> String {
            index += 1
            let rule = name == "root" ? name : "field-\(index)"
            let expression: String
            if let choices = schema["oneOf"] as? [[String: Any]] {
                expression = try choices.map { try compile($0, name: "choice") }.joined(separator: " | ")
            } else if let constant = schema["const"] {
                expression = try literal(constant)
            } else if let values = schema["enum"] as? [String], !values.isEmpty {
                expression = try values.map { try literal($0) }.joined(separator: " | ")
            } else {
                switch schema["type"] as? String {
                case "object":
                    guard schema["additionalProperties"] as? Bool == false,
                          let properties = schema["properties"] as? [String: [String: Any]],
                          let required = schema["required"] as? [String],
                          Set(required).isSubset(of: Set(properties.keys)) else { throw Failure.unsupportedSchema }
                    let keys = NativeActionSchema.ordered(properties.keys)
                    let optional = keys.filter { !required.contains($0) }
                    guard optional.count <= 8 else { throw Failure.unsupportedSchema }
                    var fieldRules: [String: String] = [:]
                    for key in keys { fieldRules[key] = try compile(properties[key]!, name: "field") }
                    var alternatives: [String] = []
                    for mask in 0..<(1 << optional.count) {
                        let chosen = keys.filter { key in required.contains(key) || (mask & (1 << optional.firstIndex(of: key)!)) != 0 }
                        let fields = try chosen.map { try literal($0) + " ws \":\" ws " + fieldRules[$0]! }
                        alternatives.append("\"{\" ws " + fields.joined(separator: " ws \",\" ws ") + " ws \"}\" ws")
                    }
                    expression = alternatives.joined(separator: " | ")
                case "string": expression = "string"
                case "integer": expression = "integer"
                default: throw Failure.unsupportedSchema
                }
            }
            rules.append(rule + " ::= " + expression)
            return rule
        }

        private func literal(_ value: Any) throws -> String {
            let bytes = try JSONSerialization.data(withJSONObject: value, options: [.fragmentsAllowed, .withoutEscapingSlashes])
            let encoded = String(decoding: bytes, as: UTF8.self)
            let literal = try JSONSerialization.data(withJSONObject: encoded, options: [.fragmentsAllowed, .withoutEscapingSlashes])
            return String(decoding: literal, as: UTF8.self)
        }
    }
}
