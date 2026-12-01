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

object InitialImplementation extends Implementation:
  type Signal[A] = Initial.Signal[A]
  type State[A] = Initial.State[A]

  def state[A](value: A): State[A] = Initial.Signal(value)
  def get[A](signal: Signal[A]): A = signal.get
  def set[A](state: State[A], value: A): Unit = state.set(value)
  def map[A, B](signal: Signal[A])(f: A => B): Signal[B] = signal.map(f)
  def product[A, B](left: Signal[A], right: Signal[B]): Signal[(A, B)] =
    left.product(right)

class InitialSuite extends SemanticsSuite(InitialImplementation):
  test("get returns most recent value of state"):
    val state = Initial.Signal(1)
    assertEquals(state.get, 1)
    state.set(2)
    assertEquals(state.get, 2)
    state.update(_ + 4)
    assertEquals(state.get, 6)
