package com.antonio.sharedtasks.domain.model

import kotlin.jvm.JvmInline

/** Identifies a person: the id of their account, the same on every device. */
@JvmInline
value class PersonId(val value: String) {
    companion object {
        /** Stands for a person whose account was deleted, so nothing kept identifies them. */
        val REMOVED = PersonId("removed")
    }
}

/** The four colors a person can pick as identifier. The initial always goes with the color. */
enum class PersonColor { PURPLE, TERRACOTTA, TEAL, GRAPHITE }

/** The profile other members of the household can see. A missing or empty [name] is kept as is. */
data class PersonProfile(
    val id: PersonId,
    val name: String?,
    val color: PersonColor,
)
