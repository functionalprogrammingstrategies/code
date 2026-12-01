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

/** Push-based caching. Each signal computes its value when it is created and
  * caches it. Each signal also holds listeners for its downstream signals.
  * Setting a root recomputes every downstream signal, depth first, so `get`
  * never has any work to do.
  */
object EagerCaching:
  trait Listener:
    private[EagerCaching] def recompute(): Unit

  trait Signal[A]:
    self =>

    /** Called when this signal's value changes. */
    private var listeners: List[Listener] = List.empty

    private[EagerCaching] def subscribe(listener: Listener): Unit =
      listeners = listener :: listeners

    protected def notifyListeners(): Unit =
      listeners.foreach(_.recompute())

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
    private var value: A = compute()

    def get: A = value

    private[EagerCaching] def recompute(): Unit =
      value = compute()
      notifyListeners()

  class State[A](initialValue: A) extends Signal[A]:
    private var value: A = initialValue

    def get: A = value

    def set(newValue: A): Unit =
      value = newValue
      notifyListeners()

    def update(f: A => A): Unit =
      set(f(value))

  object Signal:
    def apply[A](value: A): State[A] =
      State(value)
