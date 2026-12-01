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

/** Push-pull caching. Setting a root pushes invalidation downstream, marking
  * signals as dirty, which is cheap. Getting a signal pulls values, recomputing
  * only dirty signals, and only those that are needed.
  *
  * Invariant: if a signal is dirty, every signal downstream of it is dirty.
  */
object PushPull:
  trait Listener:
    private[PushPull] def invalidate(): Unit

  trait Signal[A]:
    self =>

    /** Invalidated when this signal's value may have changed. */
    private var listeners: List[Listener] = List.empty

    private[PushPull] def subscribe(listener: Listener): Unit =
      listeners = listener :: listeners

    protected def invalidateListeners(): Unit =
      listeners.foreach(_.invalidate())

    def get: A

    def map[B](f: A => B): Signal[B] =
      val signal = Derived(() => f(self.get))
      self.subscribe(signal)
      signal

    def product[B](that: Signal[B]): Signal[(A, B)] =
      val signal = Derived(() => (self.get, that.get))
      self.subscribe(signal)
      that.subscribe(signal)
      signal

  /** A signal computed from other signals. */
  class Derived[A](compute: () => A) extends Signal[A], Listener:
    private var value: A = uninitialized
    // Starts dirty, as the value has never been computed
    private var dirty: Boolean = true

    def get: A =
      if dirty then
        value = compute()
        dirty = false
      value

    private[PushPull] def invalidate(): Unit =
      // If already dirty, everything downstream is already dirty (the
      // invariant) so we can stop here
      if !dirty then
        dirty = true
        invalidateListeners()

  class State[A](initialValue: A) extends Signal[A]:
    private var value: A = initialValue

    def get: A = value

    def set(newValue: A): Unit =
      value = newValue
      invalidateListeners()

    def update(f: A => A): Unit =
      set(f(value))

  object Signal:
    def apply[A](value: A): State[A] =
      State(value)
