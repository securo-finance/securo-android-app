package com.usesecuro.core.ui.category

import androidx.compose.material.icons.materialIcon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes

/*
 * Material has a single paw ("Pets") and no dog or cat, while the web gives lucide's "dog", "cat" and
 * "paw-print" three different drawings. These two heads are drawn on Material's 24-unit grid in its
 * rounded, filled style (eyes and nose cut out of the silhouette), so they sit next to the other
 * category icons without looking borrowed.
 */

/** A cat's head: a round face with two pointed ears. */
private const val CAT_PATH =
    "M12,20.5C7.5,20.5 4,17.8 4,14C4,12.3 4.4,11 5,10L5,4.6C5,3.8 5.8,3.4 6.4,3.9L10.2,7.6" +
        "C10.8,7.5 11.4,7.4 12,7.4C12.6,7.4 13.2,7.5 13.8,7.6L17.6,3.9C18.2,3.4 19,3.8 19,4.6" +
        "L19,10C19.6,11 20,12.3 20,14C20,17.8 16.5,20.5 12,20.5Z" +
        "M9,12.2C8.4,12.2 7.9,12.8 7.9,13.6C7.9,14.4 8.4,15 9,15C9.6,15 10.1,14.4 10.1,13.6" +
        "C10.1,12.8 9.6,12.2 9,12.2Z" +
        "M15,12.2C14.4,12.2 13.9,12.8 13.9,13.6C13.9,14.4 14.4,15 15,15C15.6,15 16.1,14.4 16.1,13.6" +
        "C16.1,12.8 15.6,12.2 15,12.2Z" +
        "M11.4,17.2C11.7,17.6 12.3,17.6 12.6,17.2L13.1,16.6C13.4,16.3 13.2,16 12.8,16L11.2,16" +
        "C10.8,16 10.6,16.3 10.9,16.6Z"

/** A dog's head: a long face with two floppy ears hanging at its sides. */
private const val DOG_PATH =
    "M12,5C15.6,5 17.5,7.6 17.5,11L17.5,15C17.5,18.6 15.2,21 12,21C8.8,21 6.5,18.6 6.5,15" +
        "L6.5,11C6.5,7.6 8.4,5 12,5Z" +
        "M9.8,10.7C9.2,10.7 8.7,11.2 8.7,11.8C8.7,12.4 9.2,12.9 9.8,12.9C10.4,12.9 10.9,12.4 10.9,11.8" +
        "C10.9,11.2 10.4,10.7 9.8,10.7Z" +
        "M14.2,10.7C13.6,10.7 13.1,11.2 13.1,11.8C13.1,12.4 13.6,12.9 14.2,12.9C14.8,12.9 15.3,12.4 15.3,11.8" +
        "C15.3,11.2 14.8,10.7 14.2,10.7Z" +
        "M12,14.9C11.1,14.9 10.4,15.4 10.4,16C10.4,16.6 11.1,17.1 12,17.1C12.9,17.1 13.6,16.6 13.6,16" +
        "C13.6,15.4 12.9,14.9 12,14.9Z" +
        "M5.7,6.1L5.7,13.4C5.7,14.2 5,14.8 4.2,14.6C3,14.3 2.2,12.9 2.2,11C2.2,8.6 3.6,6.6 5.7,6.1Z" +
        "M18.3,6.1C20.4,6.6 21.8,8.6 21.8,11C21.8,12.9 21,14.3 19.8,14.6C19,14.8 18.3,14.2 18.3,13.4Z"

private fun petIcon(name: String, pathData: String): ImageVector = materialIcon(name) {
    addPath(
        pathData = addPathNodes(pathData),
        pathFillType = PathFillType.EvenOdd,
        fill = SolidColor(Color.Black),
    )
}

/** Lucide's "cat" in Material's rounded style. */
internal val CatIcon: ImageVector by lazy { petIcon("Rounded.Cat", CAT_PATH) }

/** Lucide's "dog" in Material's rounded style. */
internal val DogIcon: ImageVector by lazy { petIcon("Rounded.Dog", DOG_PATH) }
