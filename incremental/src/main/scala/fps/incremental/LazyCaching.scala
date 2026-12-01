/*
 * Copyright 2026 Creative Scala
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package fps.incremental

import scala.compiletime.uninitialized

/** Pull-based caching. Each signal caches its value, and remembers the version
  * of its upstream signals that the value was computed from. Reading a signal
  * first asks its upstream signals for their versions, which brings them up to
  * date, and only recomputes if a version has changed.
  */
object LazyCaching:
  trait Signal[A]:
    self =>

    /** Bring this signal up to date and return its version. The version changes
      * whenever the value may have changed.
      */
    private[LazyCaching] def refresh(): Long

    /** The value as of the most recent refresh. */
    private[LazyCaching] def current: A

    def get: A =
      refresh()
      current

    def map[B](f: A => B): Signal[B] =
      new Signal[B]:
        private var value: B = uninitialized
        private var version: Long = 0
        // Version of upstream the value was computed from. -1 means never.
        private var seen: Long = -1

        private[LazyCaching] def refresh(): Long =
          val upstream = self.refresh()
          if upstream != seen then
            value = f(self.current)
            seen = upstream
            version += 1
          version

        private[LazyCaching] def current: B = value

    def product[B](that: Signal[B]): Signal[(A, B)] =
      new Signal[(A, B)]:
        private var value: (A, B) = uninitialized
        private var version: Long = 0
        private var seenLeft: Long = -1
        private var seenRight: Long = -1

        private[LazyCaching] def refresh(): Long =
          val left = self.refresh()
          val right = that.refresh()
          if left != seenLeft || right != seenRight then
            value = (self.current, that.current)
            seenLeft = left
            seenRight = right
            version += 1
          version

        private[LazyCaching] def current: (A, B) = value

  class State[A](initialValue: A) extends Signal[A]:
    private var value: A = initialValue
    private var version: Long = 0

    private[LazyCaching] def refresh(): Long = version

    private[LazyCaching] def current: A = value

    def set(newValue: A): Unit =
      value = newValue
      version += 1

    def update(f: A => A): Unit =
      set(f(value))

  object Signal:
    def apply[A](value: A): State[A] =
      State(value)
