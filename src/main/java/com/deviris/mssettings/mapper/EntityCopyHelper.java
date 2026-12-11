package com.deviris.mssettings.mapper;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import java.beans.PropertyDescriptor;
import java.util.HashSet;
import java.util.Set;

public final class EntityCopyHelper {

	private EntityCopyHelper() {
	}

	public static void copyNonNull(Object source, Object target, String... ignoreProperties) {
		Set<String> ignore = new HashSet<>();
		if (ignoreProperties != null) {
			for (String property : ignoreProperties) {
				ignore.add(property);
			}
		}
		ignore.addAll(getNullPropertyNames(source));
		BeanUtils.copyProperties(source, target, ignore.toArray(String[]::new));
	}

	private static Set<String> getNullPropertyNames(Object source) {
		BeanWrapper wrapper = new BeanWrapperImpl(source);
		PropertyDescriptor[] descriptors = wrapper.getPropertyDescriptors();
		Set<String> emptyNames = new HashSet<>();
		for (PropertyDescriptor descriptor : descriptors) {
			Object value = wrapper.getPropertyValue(descriptor.getName());
			if (value == null) {
				emptyNames.add(descriptor.getName());
			}
		}
		return emptyNames;
	}
}
