import CryptoKit
import Foundation
import Security
import Shared

/// AES-256-GCM; the key cannot migrate to another device or synchronize through iCloud Keychain.
final class AppleLocalAiCipher: IosLocalAiCipherBridge {
    private let lock = NSLock()
    private let service = "uz.tafakkur.local-ai.v1"
    private let account = "database-payload-key"
    private let prefix = "ai1:"
    private let authenticatedData = Data("TafakkurAI.LocalAI.v1".utf8)

    #if DEBUG
    /// Only a fixed self-test value is used; no user content, ciphertext or key bytes are logged.
    func runStartupProbe() {
        let value = "local-ai-storage-probe"
        let success = seal(plaintext: value).flatMap { open(ciphertext: $0) } == value
        NSLog("LocalAI cipher startup probe: %@", success ? "ok" : "failed")
    }
    #endif

    func seal(plaintext: String) -> String? {
        lock.lock()
        defer { lock.unlock() }
        do {
            let box = try AES.GCM.seal(Data(plaintext.utf8), using: key(create: true), authenticating: authenticatedData)
            guard let payload = box.combined else { return nil }
            return prefix + payload.base64EncodedString()
        } catch {
            return nil
        }
    }

    func open(ciphertext: String) -> String? {
        lock.lock()
        defer { lock.unlock() }
        guard ciphertext.hasPrefix(prefix),
              let payload = Data(base64Encoded: String(ciphertext.dropFirst(prefix.count))),
              payload.count >= 28 else { return nil }
        do {
            let box = try AES.GCM.SealedBox(combined: payload)
            let decrypted = try AES.GCM.open(box, using: key(create: false), authenticating: authenticatedData)
            return String(data: decrypted, encoding: .utf8)
        } catch {
            return nil
        }
    }

    private var keyQuery: [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecAttrSynchronizable as String: false,
        ]
    }

    private func key(create: Bool) throws -> SymmetricKey {
        var query = keyQuery
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        #if DEBUG
        if status != errSecSuccess && status != errSecItemNotFound {
            NSLog("LocalAI Keychain read status: %d", status)
        }
        #endif
        if status == errSecSuccess, let bytes = result as? Data, bytes.count == 32 {
            return SymmetricKey(data: bytes)
        }
        guard status == errSecItemNotFound, create else { throw CipherFailure.unavailable }
        let created = SymmetricKey(size: .bits256)
        var attributes = keyQuery
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        attributes[kSecValueData as String] = created.withUnsafeBytes { Data($0) }
        let added = SecItemAdd(attributes as CFDictionary, nil)
        #if DEBUG
        if added != errSecSuccess && added != errSecDuplicateItem {
            NSLog("LocalAI Keychain create status: %d", added)
        }
        #endif
        if added == errSecDuplicateItem { return try key(create: false) }
        guard added == errSecSuccess else { throw CipherFailure.unavailable }
        return created
    }

    private enum CipherFailure: Error { case unavailable }
}
