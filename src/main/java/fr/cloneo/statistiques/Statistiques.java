package fr.cloneo.statistiques;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.NoSuchElementException;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

public class Statistiques {
	// CONSTANTES
	private static final Class<?> dictionaryType = Map.class;
	private static final Class<?> collectionType = Collection.class;
	private static final Class<?> stringType = String.class;
	private static final Class<?> dateType = Date.class;

	private final Queue<Object> aTraiter = new SetQueue<>();

	private final Map<Class<?>, Set<Object>> classement = new HashMap<>();

	public Map<Class<?>, Set<Object>> getClassement() {
		return classement;
	}

	private final Object objetSource;

	public Object getObjetSource() {
		return objetSource;
	}

	public Statistiques(Object object) throws IllegalArgumentException, IllegalAccessException, NoSuchMethodException,
			SecurityException, InstantiationException, InvocationTargetException {
		objetSource = object;
		aTraiter.add(objetSource);
		classe();
	}

	private void classe() throws IllegalArgumentException, IllegalAccessException, NoSuchMethodException,
			SecurityException, InstantiationException, InvocationTargetException {
		while (!aTraiter.isEmpty()) {
			traite(aTraiter.poll());
		}
	}

	private void traite(Object obj) throws IllegalArgumentException, IllegalAccessException, NoSuchMethodException,
			SecurityException, InstantiationException, InvocationTargetException {
		range(obj);
		if (obj == null || TypeExtension.isSimple(obj.getClass()))
			return;
		var champs = TypeExtension.getFields(obj.getClass(), this);
		for (var champ : champs) {
			var type = champ.type;
			var objFils = champ.get(obj);
			if (objFils == null) {
				// void.class
			} else if (type.isEnum() || champ.isSimple) {
				aTraiter(objFils);
			} else if (dictionaryType.isAssignableFrom(type)) {
				@SuppressWarnings("unchecked")
				var map = (Map<Object, Object>) objFils;
				for (var entry : map.entrySet()) {
					aTraiter(entry.getKey());
					aTraiter(entry.getValue());
				}
			} else if (type != stringType && collectionType.isAssignableFrom(type)) {
				var collection = (Collection<?>) objFils;
				for (var iter : collection) {
					aTraiter(iter);
				}
			} else if (type.getPackage() == null || !type.getPackage().getName().startsWith("System")) {
				aTraiter(objFils);
			} else if (dateType.isAssignableFrom(type)) {
				aTraiter(objFils);
			}
		}
	}

	private void range(Object obj) throws NoSuchMethodException, SecurityException, InstantiationException,
			IllegalAccessException, IllegalArgumentException, InvocationTargetException {
		if (obj != null && obj.getClass().isPrimitive()) {
			var constructor = TypeExtension.getTypeEnveloppe(obj.getClass()).getConstructor(obj.getClass());
			obj = constructor.newInstance(obj);
		}
		var set = getSet(obj);
		set.add(obj);
	}

	private void aTraiter(Object obj) {
		if (!estDejaTraite(obj))
			aTraiter.add(obj);
	}

	private boolean estDejaTraite(Object obj) {
		var set = getSet(obj);
		return set.contains(obj);
	}

	private Set<Object> getSet(Object obj) {
		Class<?> clazz = obj == null ? void.class : obj.getClass();
		return classement.computeIfAbsent(clazz, k -> new HashSet<>());
	}

	@Override
	public String toString() {
		var sb = new StringBuilder();
		sb.append("classe;nombre instances").append(System.lineSeparator());
		for (var entry : classement.entrySet()) {
			var clazz = entry.getKey();
			int nombre = entry.getValue().size();
			sb.append(clazz.getSimpleName()).append(";").append(nombre).append(System.lineSeparator());
		}
		return sb.toString();
	}

	public int getNombreInstance(Class<?> clazz) {
		return classement.get(clazz) == null ? 0 : classement.get(clazz).size();
	}

	private static class Champ {
		Field info;
		Class<?> type;
		boolean isSimple;

		Object get(Object obj) throws IllegalArgumentException, IllegalAccessException {
			return info.get(obj);
		}

		public Champ(Field info, Boolean isSimple) {
			this.info = info;
			this.isSimple = isSimple;
			if (info != null) {
				type = info.getType();
			}
		}
	}

	private static class TypeExtension {
		private static final Set<Class<?>> simpleTypes = Set.of(Boolean.class, Byte.class, Short.class, Integer.class,
				Long.class, Float.class, Double.class, String.class, Date.class, void.class, UUID.class);

		public static boolean isSimple(Class<?> type) {
			return type.isPrimitive() || type.isEnum() || simpleTypes.contains(type);
		}

		private static final Map<Class<?>, List<Champ>> serializablefieldsOfType = new HashMap<>();

		public static List<Champ> getFields(Class<?> type, Statistiques statistiques) {
			return serializablefieldsOfType.computeIfAbsent(type, t -> {
				var fields = new ArrayList<Champ>();
				var parent = t;
				var fieldstmp = new ArrayList<Field>();
				while (parent != Object.class) {
					fieldstmp.addAll(Arrays.asList(parent.getDeclaredFields()));
					parent = parent.getSuperclass();
				}
				for (var info : fieldstmp) {
					info.setAccessible(true);
					if (!Modifier.isFinal(info.getModifiers())) {
						var fieldType = info.getType();
						var champ = new Champ(info, isSimple(fieldType));
						fields.add(champ);
					}
				}
				return fields;
			});
		}

		private static final Map<Class<?>, Class<?>> dicoTypePrimitifToEnveloppe = Map.of(
				boolean.class, Boolean.class,
				char.class, Character.class,
				byte.class, Byte.class,
				short.class, Short.class,
				int.class, Integer.class,
				long.class, Long.class,
				float.class, Float.class,
				double.class, Double.class);

		public static Class<?> getTypeEnveloppe(Class<?> typePrimitif) {
			return dicoTypePrimitifToEnveloppe.get(typePrimitif);
		}
	}

	private static class SetQueue<E> implements Queue<E> {
		private final Set<E> queue = new LinkedHashSet<>();

		@Override
		public int size() {
			return queue.size();
		}

		@Override
		public boolean isEmpty() {
			return queue.isEmpty();
		}

		@Override
		public boolean contains(Object o) {
			return queue.contains(o);
		}

		@Override
		public Iterator<E> iterator() {
			return queue.iterator();
		}

		@Override
		public Object[] toArray() {
			return queue.toArray();
		}

		@Override
		public <T> T[] toArray(T[] a) {
			return queue.toArray(a);
		}

		@Override
		public boolean remove(Object o) {
			return queue.remove(o);
		}

		@Override
		public boolean containsAll(Collection<?> c) {
			return queue.containsAll(c);
		}

		@Override
		public boolean addAll(Collection<? extends E> c) {
			return queue.addAll(c);
		}

		@Override
		public boolean removeAll(Collection<?> c) {
			return queue.removeAll(c);
		}

		@Override
		public boolean retainAll(Collection<?> c) {
			return queue.retainAll(c);
		}

		@Override
		public void clear() {
			queue.clear();
		}

		@Override
		public boolean add(E e) {
			return queue.add(e);
		}

		@Override
		public boolean offer(E e) {
			return queue.add(e);
		}

		@Override
		public E remove() {
			if (queue.isEmpty())
				throw new NoSuchElementException();
			var iterator = queue.iterator();
			var e = iterator.next();
			iterator.remove();
			return e;
		}

		@Override
		public E poll() {
			if (queue.isEmpty())
				return null;
			var iterator = queue.iterator();
			var e = iterator.next();
			iterator.remove();
			return e;
		}

		@Override
		public E element() {
			if (queue.isEmpty())
				throw new NoSuchElementException();
			return queue.iterator().next();
		}

		@Override
		public E peek() {
			if (queue.isEmpty())
				return null;
			return queue.iterator().next();
		}
	}
}
