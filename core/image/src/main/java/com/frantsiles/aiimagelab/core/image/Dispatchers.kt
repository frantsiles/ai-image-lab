package com.frantsiles.aiimagelab.core.image

import javax.inject.Qualifier

/** Dispatcher para E/S (disco, MediaStore). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** Dispatcher para trabajo de CPU (procesar píxeles, inferencia en CPU). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
