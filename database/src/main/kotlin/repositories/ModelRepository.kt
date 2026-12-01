package fr.shikkanime.database.repositories

import fr.shikkanime.exposed.repositories.EntityRepository
import fr.shikkanime.models.ModelConvertible
import fr.shikkanime.models.ShikkModel
import org.jetbrains.exposed.v1.dao.Entity
import org.jetbrains.exposed.v1.dao.EntityClass

/**
 * Base repository exposing domain models on top of the framework entity reads.
 *
 * It extends the framework [EntityRepository], so implementations keep the whole framework API
 * (`findById`, `findAllByIds`, and the worker-style upsert chains `ifExists`, `newIfNotExists`,
 * `applyFlush`). Models are mapped by the entities themselves, through [ModelConvertible].
 *
 * The mapped read is named `findModelById` and not `findById` because [EntityRepository] already
 * declares the entity-level `findById`: the `Model` keyword only appears where a parent repository
 * method would otherwise be hidden.
 *
 * @param T type of the entity identifier.
 * @param ENTITY type of Exposed entity managed by this repository.
 * @param MODEL type of domain model returned by this repository.
 * @param entityClass Exposed DAO class used to create and query entities.
 */
internal abstract class ModelRepository<T : Any, ENTITY, MODEL : ShikkModel>(
    entityClass: EntityClass<T, ENTITY>
) : EntityRepository<T, ENTITY>(entityClass)
    where ENTITY : Entity<T>, ENTITY : ModelConvertible<MODEL> {
    /**
     * Finds a domain model by its identifier.
     *
     * @param id identifier to search for.
     * @return the matching model, or `null` when it does not exist.
     * @see [ModelConvertible]
     */
    open fun findModelById(id: T): MODEL? =
        findById(id)?.toModel()

    /**
     * Tells whether the stored [entity] differs from [candidate] enough to rewrite the row.
     *
     * Repositories override it to skip unchanged writes; the default `true` applies the update
     * unconditionally — the safe fallback, since a forgotten override rewrites the row instead
     * of dropping the write.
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
