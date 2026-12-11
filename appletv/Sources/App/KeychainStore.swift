import Foundation
import Security

enum KeychainStore {
    private static let service = "com.glztv.appletv"

    static func string(forKey key: String) -> String? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else {
            return UserDefaults.standard.string(forKey: "glz_fallback_\(key)")
        }
        return String(data: data, encoding: .utf8)
    }

    static func set(_ value: String?, forKey key: String) {
        let baseQuery: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: key
        ]
        SecItemDelete(baseQuery as CFDictionary)
        if let value, let data = value.data(using: .utf8) {
            var addQuery = baseQuery
            addQuery[kSecValueData as String] = data
            let status = SecItemAdd(addQuery as CFDictionary, nil)
            if status != errSecSuccess {
                UserDefaults.standard.set(value, forKey: "glz_fallback_\(key)")
            } else {
                UserDefaults.standard.removeObject(forKey: "glz_fallback_\(key)")
            }
        } else {
            UserDefaults.standard.removeObject(forKey: "glz_fallback_\(key)")
        }
    }

    static func installationId() -> String {
        if let existing = string(forKey: "installation_id"), !existing.isEmpty {
            return existing
        }
        let fresh = "atv-\(UUID().uuidString.lowercased())"
        set(fresh, forKey: "installation_id")
        return fresh
    }
}
