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

object Initial:
  trait Signal[A]:
    self =>

    def get: A

    def map[B](f: A => B): Signal[B] =
      new Signal[B]:
        def get: B = f(self.get)

    def product[B](that: Signal[B]): Signal[(A, B)] =
      new Signal[(A, B)]:
        def get: (A, B) = (self.get, that.get)

  class State[A](initialValue: A) extends Signal[A]:
    private var value: A = initialValue

    def get: A = value

    def set(newValue: A): Unit =
      value = newValue

    def update(f: A => A): Unit =
      value = f(value)

  object Signal:
    def apply[A](value: A): State[A] =
      State(value)
