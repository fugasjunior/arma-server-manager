package cz.forgottenempire.servermanager.steamauth

import cz.forgottenempire.servermanager.common.AttributeEncryptor
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import java.util.Objects

@Entity
class SteamAuth(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    var username: String? = null,
    @Convert(converter = AttributeEncryptor::class)
    var password: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SteamAuth) return false
        return username == other.username &&
            password == other.password
    }

    override fun hashCode(): Int = Objects.hash(username, password)
}
