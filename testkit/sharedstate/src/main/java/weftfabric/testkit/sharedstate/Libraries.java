/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.Set;
import java.util.regex.Pattern;

import org.objectweb.asm.Type;

/**
 * What the scan knows about code that it does not read: the JDK and the libraries of the game and the mods.
 *
 * <p>A call into a library counts in three ways. It can change what it is called on, which is decided by the name of the method. What it returns
 * comes from what was given to it, like the entry of a map. And it can run every function that was given to it or is kept in what it is called on.
 */
final class Libraries {
	private static final Pattern NAMES = Pattern.compile("(java|javax|jdk|sun|com/sun|kotlin|kotlinx|_COROUTINE|scala"
			+ "|com/google|it/unimi|org/joml|org/apache|org/slf4j|io/netty|org/jetbrains|org/intellij|org/checkerframework|com/fasterxml|com/typesafe"
			+ "|com/mojang/(serialization|datafixers|brigadier|authlib|logging|util|jtracy)|joptsimple|oshi|com/ibm|org/lwjgl|imgui|com/twelvemonkeys|com/jhlabs"
			+ "|org/spongepowered|com/llamalad7|org/objectweb|net/fabricmc/(loader|api|accesswidener|mappingio|tinyremapper)|javassist|org/antlr|org/luaj|org/yaml"
			+ "|org/snakeyaml|org/sqlite|com/electronwill|com/moandjiezana|blue/endless|org/reflections|com/auth0|com/github/benmanes|com/zaxxer|org/h2|org/mariadb"
			+ "|me/lucko/(luckperms|spark)/lib|de/bluecolored/shadow|net/kyori|com/uchuhimo|com/ezylang|io/leangen|com/flowpowered|com/mortennobel|com/madgag|io/wispforest/endec)/.*");

	/** Methods of collections, buffers and counters that change something start with one of these words, or are called like this. */
	private static final Pattern CHANGES = Pattern.compile("(add|put|remove|clear|set|offer|poll|push|pop|compute|merge|replace|retain|sort|swap|shuffle|fill|rotate"
			+ "|enqueue|dequeue|trim|ensureCapacity|take|drain|increment|decrement|getAnd|accumulate|update|append|insert|delete|invalidate|cleanUp|refresh|flip"
			+ "|write|mark|reset|release|discard|compareAnd|lazySet|weakCompare|expunge|defaultReturnValue|allocate|complete|obtrude|cancel|acquire|tryAcquire).*"
			+ "|and|andNot|or|xor|rem|reverse|intern|next\\w*|previous\\w*|skip|back|forEachRemaining|tryAdvance|changed|allChanged");
	/** Objects with methods that sound as if they changed something but return a new object. */
	private static final Pattern NEVER_CHANGE = Pattern.compile("java/util/(Optional\\w*|Comparator|stream/.*|function/.*|regex/Pattern)|com/mojang/(serialization|datafixers)/.*"
			+ "|com/google/common/(base/(?!Stopwatch)|primitives/).*|com/google/common/collect/(Immutable(?!\\w*\\$Builder).*|Ordering)|org/apache/commons/lang3/math/.*"
			+ "|com/google/gson/Gson|com/mojang/authlib/(GameProfile|properties/.*)");
	/** Those of them that can have something in them that does change, like a list in an {@code Optional}. */
	private static final Pattern KEEP_OTHERS = Pattern.compile("java/util/(Optional|function/Supplier)|com/google/common/(base/Supplier|collect/Immutable.*)|com/mojang/datafixers/util/(Pair|Either)");
	/** Objects that change although the name of the method sounds as if it only asked for something: caches, number formats, everything that is read step by step. */
	private static final Pattern CHANGES_WHEN_ASKED = Pattern.compile("(com/google/common/cache|com/github/benmanes/caffeine/cache)/\\w+\\.get\\w*"
			+ "|java/text/\\w*Format\\.(format|parse)\\w*|java/util/regex/Matcher\\.(find|matches|lookingAt|region|usePattern)|java/util/Scanner\\..*"
			+ "|java/io/\\w*(Stream|Reader|Writer|File)\\.(read|skip|flush|close)\\w*|java/nio/\\w*Buffer\\.get\\w*|io/netty/buffer/\\w+\\.(read|skip)\\w*"
			+ "|java/util/zip/\\w+\\.(inflate|deflate|end|finish)|java/security/MessageDigest\\.digest|javax/crypto/\\w+\\.doFinal"
			+ "|com/google/common/base/Stopwatch\\.(start|stop)");

	/** Methods of vectors, matrices and rotations that only read. All others write into the object itself or into the last parameter. */
	private static final Pattern READS_NUMBERS = Pattern.compile("(get|is|equals|hashCode|toString|length|dot|distance|angle|determinant|min|max|[xyzw]|m\\d\\d|properties|test|has).*");

	private static final Set<String> VALUES = Set.of("java/lang/String", "java/lang/Class", "java/util/UUID", "java/lang/Integer", "java/lang/Long", "java/lang/Double",
			"java/lang/Float", "java/lang/Boolean", "java/lang/Byte", "java/lang/Short", "java/lang/Character", "java/math/BigDecimal", "java/math/BigInteger",
			"java/util/Locale", "java/nio/file/Path", "java/io/File", "java/lang/Thread", "java/time/Instant", "java/time/Duration", "org/slf4j/Logger",
			"org/apache/logging/log4j/Logger");
	private static final Pattern COPIES = Pattern.compile("clone|copy.*|toArray|toList|collect|toCharArray|new[A-Z].*|of|to[A-Z]\\w*(Array|List|Set|Map)|concat|immutableCopy|split");

	/** Helpers that change their first argument. */
	private static final Pattern STATIC_CHANGES = Pattern.compile("(java/util/(Arrays|Collections)|com/google/common/collect/\\w+|it/unimi/dsi/fastutil/.*|kotlin/collections/\\w+)"
			+ "\\.(addAll|fill|setAll|parallel\\w+|sort|\\w*Sort|shuffle|swap|reverse|rotate|replaceAll|remove\\w*|retain\\w*|set)");
	private static final Pattern NO_FUNCTIONS = Pattern.compile("java/lang/(Object|Comparable|Number|CharSequence|Throwable|Exception)"
			+ "|(com/mojang/(serialization|datafixers(?!/util/Function)|brigadier)|com/google/gson|com/fasterxml|org/joml|kotlinx/serialization)/.*");
	private static final Pattern CONTAINERS = Pattern.compile("java/lang/(Object|Iterable)|java/util/(concurrent/(atomic/)?)?\\w*(List|Map|Map\\$Entry|Set|Collection|Collections|Arrays|Queue|Deque|Vector"
			+ "|Iterator|Optional|Objects|Reference|ReferenceArray|Array)|it/unimi/dsi/fastutil/(?!.*(Function|Operator|Consumer|Predicate)$).*|com/google/common/collect/.*");
	private static final Pattern ITERATORS = Pattern.compile(".*(Iterator|Spliterator|Enumeration)");
	private static final Pattern ORDERS = Pattern.compile(".*(Comparator|Strategy)");
	private static final Pattern KEEPERS = Pattern.compile(".*(Supplier|Lazy|Cache|Reference|ThreadLocal|Pair|Triple|Either|Map|List|Set|Table|Multimap|Queue|Future|Holder)");
	private static final Pattern CACHES = Pattern.compile("com/(google/common|github/benmanes/caffeine)/cache/.*");
	private static final Pattern FRAMES = Pattern.compile(".*/(Abstract|Forwarding)\\w*(Collection|List|Map|Queue|Set)");
	private static final Pattern EXECUTORS = Pattern.compile("java/lang/Thread|java/util/Timer|java/util/concurrent/\\w*(Execut|Future|Pool|Service)\\w*");
	private static final int[] NOTHING = {};

	private Libraries() {
	}

	/** Whether the code of this class is not read. */
	static boolean isLibrary(String name) {
		return name.startsWith("[") || NAMES.matcher(name).matches();
	}

	/** Whether an object of this library can have functions in it that matter here. Those of codecs only build values and take them apart. */
	static boolean canRunFunctions(String type) {
		return isLibrary(type) && !isValue(type) && !NO_FUNCTIONS.matcher(type).matches();
	}

	/** Whether this is a function that tells a map or a list which entries are equal or smaller. */
	static boolean isOrder(String type) {
		return ORDERS.matcher(type).matches();
	}

	/** Whether the name of a method of a collection says that it changes something. */
	static boolean isChange(String method) {
		return CHANGES.matcher(method).matches();
	}

	/** Whether the class has the methods of a list or a map but leaves it to the classes below where the content is. */
	static boolean isFrame(String type) {
		return FRAMES.matcher(type).matches();
	}

	/** Whether objects of this library only keep other objects. */
	static boolean isContainer(String type) {
		return CONTAINERS.matcher(type).matches();
	}

	/** Whether an object of this generic class keeps what it is made for, like a list. A function or a codec does not. */
	static boolean holdsArguments(String type) {
		return isContainer(type) || KEEPERS.matcher(type).matches();
	}

	/** Whether the second type keeps an object of the first one to ask it while it works: a cache asks for values, a map or a list which entries are equal. */
	static boolean isAsked(String type, String keeper) {
		return CACHES.matcher(keeper).matches() && CACHES.matcher(type).matches() || isContainer(keeper) && isOrder(type);
	}

	/** Whether functions that are given to it run on other threads. */
	static boolean runsLater(String type) {
		return EXECUTORS.matcher(type).matches();
	}

	/** Numbers of the arguments that this method changes, or whose content it changes. The object itself has number 0. */
	static int[] changes(String owner, String name, String descriptor, boolean isStatic) {
		if (name.startsWith("<") || neverChanges(owner)) return NOTHING;

		if (owner.startsWith("org/joml/")) {
			int last = Type.getArgumentCount(descriptor);
			return isStatic || READS_NUMBERS.matcher(name).matches() ? NOTHING : new int[] {0, last};
		} else if (isStatic) {
			if (name.equals("arraycopy")) return new int[] {2};

			return STATIC_CHANGES.matcher(owner + "." + name).matches() ? new int[] {0} : NOTHING;
		}

		// going one step further changes the iterator, which everybody makes for himself; only these three change the collection
		if (ITERATORS.matcher(owner).matches()) return name.equals("remove") || name.equals("set") || name.equals("add") ? new int[] {0} : NOTHING;

		boolean setsHalfOfPair = (name.equals("left") || name.equals("right")) && !descriptor.startsWith("()");
		boolean changes = setsHalfOfPair || CHANGES.matcher(name).matches() || CHANGES_WHEN_ASKED.matcher(owner + "." + name).matches();
		return changes ? new int[] {0} : NOTHING;
	}

	/** Whether an object of this type is the same for ever. It can still have functions in it that change something else. */
	static boolean neverChanges(String type) {
		return isValue(type) || NEVER_CHANGE.matcher(type).matches();
	}

	/** Whether something in an object of this type can change without a change of the object itself. */
	static boolean hasContent(String type) {
		return !neverChanges(type) || KEEP_OTHERS.matcher(type).matches();
	}

	static boolean isIterator(String type) {
		return ITERATORS.matcher(type).matches();
	}

	/** Whether even a method that only reads changes an object that was made like this: it throws old entries away, or puts the entry at the end. */
	static boolean changesWhenRead(String type, String constructor) {
		return type.equals("java/util/WeakHashMap") || type.equals("java/util/LinkedHashMap") && constructor.equals("(IFZ)V");
	}

	/** Whether a value of this type has nothing in it that can change. */
	static boolean isValue(String type) {
		return VALUES.contains(type);
	}

	/** Whether objects of this class only have numbers and letters in them and return themselves, like vectors. */
	static boolean holdsNumbers(String owner) {
		return owner.startsWith("org/joml/") || owner.startsWith("java/lang/String");
	}

	/** Whether the method belongs to something that is put together step by step, and returns the same object for the next step. */
	static boolean returnsItself(String owner, String descriptor) {
		return owner.endsWith("$Builder") && Type.getReturnType(descriptor).getInternalName().endsWith("$Builder");
	}

	/** Whether the answer is a new object with a copy of what was given. */
	static boolean copies(String name) {
		return COPIES.matcher(name).matches();
	}
}
