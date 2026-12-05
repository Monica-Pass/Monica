package takagi.ru.monica.autofill_ng

import takagi.ru.monica.data.CustomFieldDao
import takagi.ru.monica.data.model.PasswordUrlRules

internal object PasswordUrlRuleStore {
    suspend fun load(dao: CustomFieldDao, ids: List<Long>): Map<Long, List<PasswordUrlRules.Rule>> =
        ids.distinct().chunked(800).flatMap { dao.getUrlMatchRules(it) }.groupBy { it.entryId }
            .mapValues { (_, fields) ->
                // Only identical understood copies agree; conflicts still disable matching.
                PasswordUrlRules.readValues(fields.map { it.value }).orEmpty()
            }
}
