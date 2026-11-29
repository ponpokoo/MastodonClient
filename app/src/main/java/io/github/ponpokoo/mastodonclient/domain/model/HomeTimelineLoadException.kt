package io.github.ponpokoo.mastodonclient.domain.model

import java.io.IOException

enum class HomeTimelineLoadFailure { Offline, Partial, Preparing, EmptyResponse }

class HomeTimelineLoadException(val failure: HomeTimelineLoadFailure) : IOException(failure.name)
