package com.x8bit.bitwarden.data.vault.datasource.disk.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.x8bit.bitwarden.data.vault.datasource.disk.entity.CipherEntity
import kotlinx.coroutines.flow.Flow

/**
 * Provides methods for inserting, retrieving, and deleting ciphers from the database using the
 * [CipherEntity].
 */
@Suppress("TooManyFunctions")
@Dao
interface CiphersDao {

    /**
     * Inserts multiple ciphers into the database.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCiphers(ciphers: List<CipherEntity>)

    /**
     * Retrieves all ciphers from the database for a given [userId] as a [Flow].
     */
    @Query("SELECT * FROM ciphers WHERE user_id = :userId")
    fun getAllCiphersFlow(
        userId: String,
    ): Flow<List<CipherEntity>>

    /**
     * Retrieves all ciphers from the database for a given [userId].
     */
    @Query("SELECT * FROM ciphers WHERE user_id = :userId")
    suspend fun getAllCiphers(
        userId: String,
    ): List<CipherEntity>

    /**
     * Retrieves all ciphers from the database with the given [cipherIds] for a given [userId].
     */
    @Query("SELECT * FROM ciphers WHERE user_id = :userId AND id IN (:cipherIds)")
    suspend fun getSelectedCiphers(
        userId: String,
        cipherIds: List<String>,
    ): List<CipherEntity>

    /**
     * Retrieves all login type ciphers from the database for a given [userId].
     */
    @Query("SELECT * FROM ciphers WHERE user_id = :userId AND cipher_type = 1")
    suspend fun getAllLoginCiphers(
        userId: String,
    ): List<CipherEntity>

    /**
     * Retrieves a cipher from the database for a given [userId] and [cipherId].
     */
    @Query("SELECT * FROM ciphers WHERE user_id = :userId AND id = :cipherId LIMIT 1")
    suspend fun getCipher(
        userId: String,
        cipherId: String,
    ): CipherEntity?

    /**
     * Deletes all the stored ciphers associated with the given [userId]. This will return the
     * number of rows deleted by this query.
     */
    @Query("DELETE FROM ciphers WHERE user_id = :userId")
    suspend fun deleteAllCiphers(userId: String): Int

    /**
     * Deletes the specified cipher associated with the given [userId] and [cipherId]. This will
     * return the number of rows deleted by this query.
     */
    @Query("DELETE FROM ciphers WHERE user_id = :userId AND id = :cipherId")
    suspend fun deleteCipher(userId: String, cipherId: String): Int

    /**
     * Deletes the stored ciphers associated with the given [userId] whose IDs are in [cipherIds].
     * This will return the number of rows deleted by this query.
     */
    @Query("DELETE FROM ciphers WHERE user_id = :userId AND id IN (:cipherIds)")
    suspend fun deleteSelectedCiphers(userId: String, cipherIds: List<String>): Int

    /**
     * Deletes all the stored ciphers associated with the given [userId] and then add all new
     * [ciphers] to the database. This will return `true` if any changes were made to the database
     * and `false` otherwise.
     */
    @Transaction
    suspend fun replaceAllCiphers(userId: String, ciphers: List<CipherEntity>): Boolean {
        val deletedCiphersCount = deleteAllCiphers(userId)
        insertCiphers(ciphers)
        return deletedCiphersCount > 0 || ciphers.isNotEmpty()
    }

    /**
     * Checks if the user has any personal ciphers (ciphers with null organizationId).
     * Returns a Flow that emits true if personal ciphers exist, false otherwise.
     *
     * This query is optimized for vault migration checks and uses the indexed
     * organization_id column to avoid loading full cipher JSON.
     */
    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM ciphers
            WHERE user_id = :userId
            AND organization_id IS NULL
            LIMIT 1
        )
    """)
    fun hasPersonalCiphersFlow(userId: String): Flow<Boolean>

    /**
     * Checks if the user has any ciphers. Returns a Flow that emits true if any ciphers exist,
     * false otherwise.
     *
     * This query avoids loading the full cipher JSON.
     */
    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM ciphers
            WHERE user_id = :userId
            LIMIT 1
        )
    """)
    fun hasCiphersFlow(userId: String): Flow<Boolean>

    /**
     * Checks if the user has any personal login ciphers (login ciphers with null
     * organizationId). Returns a Flow that emits true if any exist, false otherwise.
     *
     * This query avoids loading the full cipher JSON.
     */
    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM ciphers
            WHERE user_id = :userId
            AND cipher_type = 1
            AND organization_id IS NULL
            LIMIT 1
        )
    """)
    fun hasPersonalLoginCiphersFlow(userId: String): Flow<Boolean>
}
