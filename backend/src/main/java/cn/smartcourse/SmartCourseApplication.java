package cn.smartcourse;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("cn.smartcourse.mapper")
public class SmartCourseApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartCourseApplication.class, args);
    }
}
