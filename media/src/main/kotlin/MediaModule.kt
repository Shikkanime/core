package fr.shikkanime.media

import org.koin.core.annotation.ComponentScan
import org.koin.core.annotation.Module

/**
 * Koin module exposing `:media` services discovered under `fr.shikkanime.media`.
 */
@Module
@ComponentScan("fr.shikkanime.media")
class MediaModule
