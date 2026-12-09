package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeMessageDao {
    @Query("SELECT * FROM episode_messages ORDER BY createdAt ASC, id ASC")
    fun observeAllMessages(): Flow<List<EpisodeMessageEntity>>

    @Query("SELECT * FROM episode_messages ORDER BY createdAt ASC, id ASC")
    suspend fun getAllMessages(): List<EpisodeMessageEntity>

    @Query("SELECT * FROM episode_messages ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessagesDesc(limit: Int): List<EpisodeMessageEntity>

    @Query("SELECT * FROM episode_messages WHERE dateKey = :dateKey ORDER BY createdAt ASC, id ASC")
    suspend fun getMessagesByDate(dateKey: String): List<EpisodeMessageEntity>

    @Query("SELECT * FROM episode_messages WHERE dateKey = :dateKey ORDER BY createdAt ASC, id ASC")
    fun observeMessagesByDate(dateKey: String): Flow<List<EpisodeMessageEntity>>

    @Query("SELECT * FROM episode_messages WHERE id IN (:ids)")
    suspend fun getMessagesByIds(ids: List<Long>): List<EpisodeMessageEntity>

    @Query("SELECT * FROM episode_messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: Long): EpisodeMessageEntity?

    @Query("SELECT COUNT(*) FROM episode_messages WHERE dateKey = :dateKey AND role = 'USER'")
    suspend fun countUserMessagesOnDate(dateKey: String): Int

    @Query("SELECT DISTINCT dateKey FROM episode_messages WHERE role = 'USER' ORDER BY dateKey DESC")
    fun observeActiveDateKeys(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: EpisodeMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<EpisodeMessageEntity>)

    @Query("DELETE FROM episode_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM episode_messages")
    suspend fun deleteAll()
}

@Dao
interface MemoryNeuronDao {
    @Query("SELECT * FROM memory_neurons ORDER BY pinned DESC, lastActivatedAt DESC")
    fun observeAllNeurons(): Flow<List<MemoryNeuronEntity>>

    @Query("SELECT * FROM memory_neurons WHERE status = 'ACTIVE' ORDER BY pinned DESC, lastActivatedAt DESC")
    suspend fun getActiveNeurons(): List<MemoryNeuronEntity>

    @Query("SELECT * FROM memory_neurons ORDER BY id ASC")
    suspend fun getAllNeurons(): List<MemoryNeuronEntity>

    @Query("SELECT * FROM memory_neurons WHERE id IN (:ids)")
    suspend fun getNeuronsByIds(ids: List<Long>): List<MemoryNeuronEntity>

    @Query("SELECT * FROM memory_neurons WHERE id = :id LIMIT 1")
    suspend fun getNeuronById(id: Long): MemoryNeuronEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(neuron: MemoryNeuronEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(neurons: List<MemoryNeuronEntity>)

    @Update
    suspend fun update(neuron: MemoryNeuronEntity)

    @Query("UPDATE memory_neurons SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE memory_neurons SET status = :status, supersededById = :supersededById WHERE id = :id")
    suspend fun markSuperseded(id: Long, status: String, supersededById: Long?)

    @Query("DELETE FROM memory_neurons WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory_neurons")
    suspend fun deleteAll()
}

@Dao
interface SynapseEdgeDao {
    @Query("SELECT * FROM synapse_edges ORDER BY weight DESC")
    fun observeAllEdges(): Flow<List<SynapseEdgeEntity>>

    @Query("SELECT * FROM synapse_edges ORDER BY id ASC")
    suspend fun getAllEdges(): List<SynapseEdgeEntity>

    @Query("SELECT * FROM synapse_edges WHERE fromNeuronId IN (:ids) OR toNeuronId IN (:ids)")
    suspend fun getEdgesConnectedTo(ids: List<Long>): List<SynapseEdgeEntity>

    @Query(
        """
        SELECT * FROM synapse_edges
        WHERE (fromNeuronId = :a AND toNeuronId = :b)
           OR (fromNeuronId = :b AND toNeuronId = :a)
        LIMIT 1
        """
    )
    suspend fun findEdgeBetween(a: Long, b: Long): SynapseEdgeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(edge: SynapseEdgeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(edges: List<SynapseEdgeEntity>)

    @Update
    suspend fun update(edge: SynapseEdgeEntity)

    @Query("DELETE FROM synapse_edges WHERE fromNeuronId = :neuronId OR toNeuronId = :neuronId")
    suspend fun deleteEdgesForNeuron(neuronId: Long)

    @Query("DELETE FROM synapse_edges")
    suspend fun deleteAll()
}

@Dao
interface DiaryEntryDao {
    @Query("SELECT * FROM diary_entries ORDER BY dateKey DESC")
    fun observeAllDiaries(): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM diary_entries ORDER BY dateKey DESC")
    suspend fun getAllDiaries(): List<DiaryEntryEntity>

    @Query("SELECT * FROM diary_entries WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDiaryByDate(dateKey: String): DiaryEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DiaryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<DiaryEntryEntity>)

    @Query("DELETE FROM diary_entries WHERE dateKey = :dateKey")
    suspend fun deleteByDate(dateKey: String)

    @Query("DELETE FROM diary_entries")
    suspend fun deleteAll()
}

@Dao
interface RelationshipTraitDao {
    @Query("SELECT * FROM relationship_traits ORDER BY updatedAt DESC")
    fun observeAllTraits(): Flow<List<RelationshipTraitEntity>>

    @Query("SELECT * FROM relationship_traits ORDER BY updatedAt DESC")
    suspend fun getAllTraits(): List<RelationshipTraitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(trait: RelationshipTraitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(traits: List<RelationshipTraitEntity>)

    @Update
    suspend fun update(trait: RelationshipTraitEntity)

    @Query("DELETE FROM relationship_traits WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM relationship_traits")
    suspend fun deleteAll()
}
