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

import org.scalacheck.Gen
import org.scalacheck.Prop

/** The operations every incremental computing implementation provides. Each
  * step in the case study (naive, cached, push, push-pull, ...) has its own
  * `Signal` and `State` types, so the harness works through this interface
  * instead of any one of them.
  */
trait Implementation:
  type Signal[A]
  type State[A] <: Signal[A]

  def state[A](value: A): State[A]
  def get[A](signal: Signal[A]): A
  def set[A](state: State[A], value: A): Unit
  def map[A, B](signal: Signal[A])(f: A => B): Signal[B]
  def product[A, B](left: Signal[A], right: Signal[B]): Signal[(A, B)]

/** Unary functions used in generated programs. A data type, rather than an
  * arbitrary function, so failing programs print readably.
  */
enum Fn1:
  case Add(amount: Int)
  case Times(factor: Int)
  case Negate

  def apply(x: Int): Int =
    this match
      case Add(amount)   => x + amount
      case Times(factor) => x * factor
      case Negate        => -x

/** Binary functions used in generated programs. */
enum Fn2:
  case Plus
  case Minus
  case Times

  def apply(x: Int, y: Int): Int =
    this match
      case Plus  => x + y
      case Minus => x - y
      case Times => x * y

/** A node in the dependency graph. Nodes are numbered with the roots first,
  * followed by `nodes` in order. A node may only refer to nodes with a lower
  * number, so every program is a DAG. Shared references give diamonds.
  */
enum Node:
  case Map(source: Int, f: Fn1)
  case Combine(left: Int, right: Int, f: Fn2)

/** Something the user does to the graph: change a root, or read any node. */
enum Action:
  case Set(root: Int, value: Int)
  case Get(node: Int)

/** A description of a dependency graph and what to do with it. This is a
  * reified program: the model and each implementation interpret it.
  */
final case class Program(
    roots: List[Int],
    nodes: List[Node],
    actions: List[Action]
):
  def size: Int = roots.size + nodes.size

object Program:
  val genFn1: Gen[Fn1] =
    Gen.oneOf(
      Gen.choose(-10, 10).map(Fn1.Add(_)),
      Gen.choose(-3, 3).map(Fn1.Times(_)),
      Gen.const(Fn1.Negate)
    )

  val genFn2: Gen[Fn2] = Gen.oneOf(Fn2.values.toSeq)

  /** Generate a node that may refer to any of the first `available` nodes. */
  def genNode(available: Int): Gen[Node] =
    val ref = Gen.choose(0, available - 1)
    Gen.oneOf(
      for
        source <- ref
        f <- genFn1
      yield Node.Map(source, f),
      for
        left <- ref
        right <- ref
        f <- genFn2
      yield Node.Combine(left, right, f)
    )

  def genNodes(roots: Int, count: Int): Gen[List[Node]] =
    (0 until count).foldLeft(Gen.const(List.empty[Node])) { (acc, i) =>
      acc.flatMap(nodes => genNode(roots + i).map(node => nodes :+ node))
    }

  def genAction(roots: Int, size: Int): Gen[Action] =
    Gen.frequency(
      1 -> (for
        root <- Gen.choose(0, roots - 1)
        value <- Gen.choose(-100, 100)
      yield Action.Set(root, value)),
      2 -> Gen.choose(0, size - 1).map(Action.Get(_))
    )

  val genProgram: Gen[Program] =
    for
      rootCount <- Gen.choose(1, 4)
      roots <- Gen.listOfN(rootCount, Gen.choose(-100, 100))
      nodeCount <- Gen.choose(0, 12)
      nodes <- genNodes(rootCount, nodeCount)
      actionCount <- Gen.choose(0, 30)
      actions <- Gen.listOfN(
        actionCount,
        genAction(rootCount, rootCount + nodeCount)
      )
    yield Program(roots, nodes, actions)

  /** The meaning of a program: each `Get` returns the value of the node
    * computed from scratch with the current root values. No caching, no state
    * beyond the roots, so it is obviously correct.
    */
  def model(program: Program): List[Int] =
    var roots = program.roots.toVector

    def evalAll: Vector[Int] =
      program.nodes.foldLeft(roots) { (values, node) =>
        node match
          case Node.Map(source, f)          => values :+ f(values(source))
          case Node.Combine(left, right, f) =>
            values :+ f(values(left), values(right))
      }

    program.actions.flatMap {
      case Action.Set(root, value) =>
        roots = roots.updated(root, value)
        None
      case Action.Get(node) =>
        Some(evalAll(node))
    }

  /** Build the program's graph with the given implementation, then perform the
    * actions.
    *
    * Work is the number of times a node's function is applied, i.e. the number
    * of node (re)computations. Building a tuple in `product` is not counted, as
    * every `Combine` node applies its function exactly once per computation.
    */
  def run(impl: Implementation)(program: Program): Result =
    var count = 0

    def counted[A](f: A => Int): A => Int =
      a =>
        count += 1
        f(a)

    /** Run `body` and return its result with the work it did. */
    def measure[A](body: => A): (A, Int) =
      val before = count
      val result = body
      (result, count - before)

    val ((roots, signals), setupWork) = measure {
      val roots: Vector[impl.State[Int]] =
        program.roots.toVector.map(impl.state)

      val signals: Vector[impl.Signal[Int]] =
        program.nodes.foldLeft(roots: Vector[impl.Signal[Int]]) {
          (signals, node) =>
            node match
              case Node.Map(source, f) =>
                signals :+ impl.map(signals(source))(counted(f(_)))
              case Node.Combine(left, right, f) =>
                signals :+ impl.map(
                  impl.product(signals(left), signals(right))
                )(counted((l, r) => f(l, r)))
        }

      (roots, signals)
    }

    val steps = program.actions.map {
      case Action.Set(root, value) =>
        val (_, work) = measure(impl.set(roots(root), value))
        Step(None, work)
      case Action.Get(node) =>
        val (value, work) = measure(impl.get(signals(node)))
        Step(Some(value), work)
    }

    Result(setupWork, steps)

  /** The implementation agrees with the model on every generated program. */
  def agreesWithModel(impl: Implementation): Prop =
    Prop.forAll(genProgram)(program =>
      run(impl)(program).values == model(program)
    )

  /** On every generated program, `better` does no more total work than
    * `worse`.
    */
  def doesNoMoreWorkThan(better: Implementation, worse: Implementation): Prop =
    Prop.forAll(genProgram) { program =>
      val b = run(better)(program).totalWork
      val w = run(worse)(program).totalWork
      Prop(b <= w) :| s"work: $b > $w"
    }

/** The outcome of one action: the value read, if it was a `Get`, and the number
  * of node computations it caused.
  */
final case class Step(value: Option[Int], work: Int)

/** The outcome of running a program: work done building the graph, and the
  * outcome of each action.
  */
final case class Result(setupWork: Int, steps: List[Step]):
  def values: List[Int] = steps.flatMap(_.value)
  def totalWork: Int = setupWork + steps.map(_.work).sum
