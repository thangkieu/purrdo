package com.thangkieu.tick.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import java.io.File

/** Purrdo's own typeface. */
expect val Hanken: FontFamily

/** The same style with letters as thick as the typeface draws them. A Mac thickens them unless told not to. */
expect fun TextStyle.trueWeight(): TextStyle

/** The app's colours taken from the wallpaper, or null where that isn't possible. */
@Composable
expect fun wallpaperColorScheme(dark: Boolean): ColorScheme?

/** Whether a photo can be drawn soft. */
expect val canBlur: Boolean

/** One of the pictures that come with Purrdo, by its file name without the ending. */
@Composable
expect fun ownPicture(name: String): Painter

expect fun loadOwnPicture(context: AppContext, name: String): ImageBitmap

/** Saves a picked photo as a JPEG in [target], upright and at most [longest] pixels long. False if it can't be read. */
expect fun copyPhoto(context: AppContext, place: String, longest: Int, target: File): Boolean

/** Reads a photo, at about 1/[shrink] of its size. */
expect fun readPhoto(file: File, shrink: Int): ImageBitmap?

expect fun ImageBitmap.scaledTo(width: Int, height: Int): ImageBitmap

expect fun ImageBitmap.part(left: Int, top: Int, width: Int, height: Int): ImageBitmap

/** A picture made of ARGB pixels, row by row. */
expect fun pictureOf(pixels: IntArray, width: Int, height: Int): ImageBitmap

fun ImageBitmap.pixels(): IntArray = IntArray(width * height).also { readPixels(it) }
