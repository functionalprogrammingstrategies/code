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

import org.scalacheck.Prop

object LazyCachingImplementation extends Implementation:
  type Signal[A] = LazyCaching.Signal[A]
  type State[A] = LazyCaching.State[A]

  def state[A](value: A): State[A] = LazyCaching.Signal(value)
  def get[A](signal: Signal[A]): A = signal.get
  def set[A](state: State[A], value: A): Unit = state.set(value)
  def map[A, B](signal: Signal[A])(f: A => B): Signal[B] = signal.map(f)
  def product[A, B](left: Signal[A], right: Signal[B]): Signal[(A, B)] =
    left.product(right)

class LazyCachingSuite extends SemanticsSuite(LazyCachingImplementation):
  property("does no more work than Initial"):
    Program.doesNoMoreWorkThan(LazyCachingImplementation, InitialImplementation)

  property("reading again without a change does no work"):
    Prop.forAll(Program.genProgram) { program =>
      // Follow every Get with a second Get of the same node
      val doubled = program.copy(actions = program.actions.flatMap {
        case get: Action.Get => List(get, get)
        case set             => List(set)
      })
      val steps = Program.run(LazyCachingImplementation)(doubled).steps
      val repeats = steps.zip(doubled.actions).sliding(2).collect {
        case List((_, a: Action.Get), (step, b: Action.Get)) if a == b => step
      }
      repeats.forall(_.work == 0)
    }

  test("diamond computes the shared node once per change"):
    // Node 1 is used twice by node 2
    val program = Program(
      roots = List(1),
      nodes = List(Node.Map(0, Fn1.Add(1)), Node.Combine(1, 1, Fn2.Plus)),
      actions = List(
        Action.Get(2),
        Action.Get(2),
        Action.Set(0, 5),
        Action.Get(2)
      )
    )
    val result = Program.run(LazyCachingImplementation)(program)
    assertEquals(result.values, List(4, 4, 12))
    // Initial does 3, 3, 0, 3
    assertEquals(result.steps.map(_.work), List(2, 0, 0, 2))

  test("a leaf that falls behind catches up in one recomputation"):
    // A Y: root 0 -> node 1 -> leaves 2 and 3
    val readLeft = (1 to 5).toList.flatMap(v =>
      List(Action.Set(0, v), Action.Get(2))
    )
    val program = Program(
      roots = List(0),
      nodes = List(
        Node.Map(0, Fn1.Add(1)),
        Node.Map(1, Fn1.Times(2)),
        Node.Map(1, Fn1.Times(3))
      ),
      actions = Action.Get(3) :: readLeft ::: List(Action.Get(3))
    )
    val result = Program.run(LazyCachingImplementation)(program)
    assertEquals(result.values.last, 18)
    // The intermediate node is already up to date from reading the left leaf,
    // so only the right leaf recomputes, once, even though the intermediate
    // node's version has moved on by 5 since the right leaf last saw it
    assertEquals(result.steps.last.work, 1)
