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

import munit.FunSuite
import org.scalacheck.Test

/** Checks the harness itself. A property that never fails tells us nothing, so
  * make sure it catches the bug we most expect: a cache that is never
  * invalidated.
  */
class HarnessSuite extends FunSuite:
  /** `map` computes its value once and then never again. */
  object StaleCache extends Implementation:
    type Signal[A] = Initial.Signal[A]
    type State[A] = Initial.State[A]

    def state[A](value: A): State[A] = Initial.Signal(value)
    def get[A](signal: Signal[A]): A = signal.get
    def set[A](state: State[A], value: A): Unit = state.set(value)
    def map[A, B](signal: Signal[A])(f: A => B): Signal[B] =
      new Initial.Signal[B]:
        lazy val cached = f(signal.get)
        def get: B = cached
    def product[A, B](left: Signal[A], right: Signal[B]): Signal[(A, B)] =
      left.product(right)

  test("harness detects a stale cache"):
    val result = Test.check(
      Test.Parameters.default,
      Program.agreesWithModel(StaleCache)
    )
    assert(!result.passed, "expected the stale cache to be detected")

  test("model recomputes after set"):
    val program = Program(
      roots = List(1, 2),
      nodes = List(Node.Combine(0, 1, Fn2.Plus), Node.Map(2, Fn1.Times(10))),
      actions = List(
        Action.Get(3),
        Action.Set(0, 5),
        Action.Get(2),
        Action.Get(3)
      )
    )
    assertEquals(Program.model(program), List(30, 7, 70))

  test("harness detects extra work"):
    // The stale cache does less work than Initial, so Initial must fail
    val result = Test.check(
      Test.Parameters.default,
      Program.doesNoMoreWorkThan(InitialImplementation, StaleCache)
    )
    assert(!result.passed, "expected Initial to do more work than the cache")

  test("work counts node computations"):
    // A diamond: node 1 is used twice by node 2
    val program = Program(
      roots = List(1),
      nodes = List(Node.Map(0, Fn1.Add(1)), Node.Combine(1, 1, Fn2.Plus)),
      actions = List(Action.Get(2), Action.Set(0, 5), Action.Get(0))
    )
    val result = Program.run(InitialImplementation)(program)
    assertEquals(result.setupWork, 0)
    // Get(2) computes node 2 once and node 1 twice; Set and reading a root
    // compute nothing
    assertEquals(result.steps.map(_.work), List(3, 0, 0))
    assertEquals(result.totalWork, 3)
