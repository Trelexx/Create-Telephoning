package dev.telephoning;

import java.util.*;

record Numbers(int codeDigits, int digits, String separator) {
    boolean valid(String text, int length) {
        return text.length() == length && text.chars().allMatch(c -> c >= '0' && c <= '9');
    }
    String full(String code, String ext) { return code + separator + ext; }
    String resolve(String local, String input) {
        if (valid(input, digits)) return full(local, input);
        if (!separator.isEmpty() && input.length() == digits + codeDigits + 1 && input.startsWith(separator, codeDigits))
            input = input.substring(0,codeDigits) + input.substring(codeDigits+1);
        return valid(input, digits + codeDigits) ? full(input.substring(0,codeDigits), input.substring(codeDigits)) : "";
    }
    static String free(Set<String> used, int width, int preferred) {
        int count = (int)Math.pow(10,width);
        int start = preferred < count ? preferred : 1;
        for (int i=0; i<=used.size() && i<count; i++) {
            String n = Integer.toString((start+i)%count);
            n = "0".repeat(width-n.length()) + n;
            if (!used.contains(n)) return n;
        }
        return "";
    }
}
