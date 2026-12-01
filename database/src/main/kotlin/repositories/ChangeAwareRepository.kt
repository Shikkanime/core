package fr.shikkanime.database.repositories

import fr.shikkanime.exposed.repositories.EntityRepository
import org.jetbrains.exposed.v1.dao.Entity
import org.jetbrains.exposed.v1.dao.EntityClass

/**
 * Repository base adding the change-gated upsert to the framework entity reads.
 *
 * [hasChanged] decides whether an existing row takes the candidate; it defaults to `true`,
 * the safe fallback that rewrites the row instead of dropping the write. Flat model
 * repositories inherit it through [ModelRepository]; aggregate repositories extend this
 * directly because their `findModelById` returns a `*WithChildren` aggregate that cannot
 * fit [ModelRepository]'s model type.
 *
 * @param T type of the entity identifier.
 * @param ENTITY type of Exposed entity managed by this repository.
 * @param MODEL type of domain model the entity is compared and updated against.
 * @param entityClass Exposed DAO class used to create and query entities.
 */
internal abstract class ChangeAwareRepository<T : Any, ENTITY : Entity<T>, MODEL>(
    entityClass: EntityClass<T, ENTITY>
) : EntityRepository<T, ENTITY>(entityClass) {

    /**
     * Tells whether [candidate] carries a change the stored [entity] may take.
     *
     * Repositories override it to skip unchanged writes, and may fold a write guard into the
     * same predicate (the manual-image rule in `ImageRepositoryImpl`); the default `true`
     * applies the update unconditionally — the safe fallback, since a forgotten override
     * rewrites the row instead of dropping the write.
     *
     * @param stored entity as currently stored in database.
     * @param candidate model the stored entity is compared against.
     * @return `true` when the update block of `ifExistsAndHasChanged` must run.
     */
    protected open fun hasChanged(stored: ENTITY, candidate: MODEL): Boolean =
        true

    /**
     * Applies [update] to the existing entity when [hasChanged] accepts [candidate].
     *
     * The entity flows through the chain untouched when the predicate refuses the write, so
     * `newIfNotExists` still sees the stored row. [update] assigns the fields to persist;
     * `updatedAt` stays the caller's responsibility so every stamped column is visible at the
     * call site.
     *
     * @param candidate model the stored entity is compared and updated against.
     * @param update mutation applied to the existing entity.
     * @return the entity, updated or untouched.
     */
    protected fun ENTITY?.ifExistsAndHasChanged(
        candidate: MODEL,
        update: ENTITY.(MODEL) -> Unit
    ): ENTITY? =
        this?.apply {
            if (hasChanged(this, candidate)) {
                update(candidate)
            }
        }
}
