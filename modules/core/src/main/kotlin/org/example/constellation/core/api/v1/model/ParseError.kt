package org.example.constellation.core.api.v1.model

/**
 * A failure encountered while scanning an individual class file.
 *
 * @property origin Path of the failed class file.
 * @property message Diagnostic from the scanner or the exception type.
 */
data class ParseError(val origin: String, val message: String)
