grammar Javamm;

@header {
    package pt.up.fe.comp2025;
}

CLASS : 'class' ;
INT : 'int' ;
PUBLIC : 'public' ;
RETURN : 'return' ;

INTEGER : [0] | ([1-9][0-9]*) ;
ID : [a-zA-Z_$] [a-zA-Z_0-9$]* ;

//Comments
COMMENT : '/*' .*? '*/' -> skip ;
LINE_COMMENT : '//' .*? '\n' -> skip ;

WS : [ \t\n\r\f]+ -> skip ;


param
    : returnType=type name=ID #RegularParam
    | returnType=type '...' name=ID #VarargsParam
    ;

/*
regularParams
    : param (',' param)*
    ;

varargsParams
    : 'int' '...' name=ID
    ;

paramList
    : regularParams (',' varargsParams)?
    | varargsParams
    ;
*/

returnStmt
    : 'return' expr ';'
    ;

ifExpr
    : 'if' '(' expr ')' stmt;

elseifExpr
    : 'else if' '(' expr ')' stmt;

elseExpr
    : 'else' stmt;

program
    : stmt + EOF
    | (importDecl)* classDecl EOF
    ;

importDecl
    : 'import' path+=ID ('.' path+=ID)* ';'
    ;

classDecl
    : 'class' name=ID ('extends' superClass=ID)? '{' varDecl* methodDecl* '}' #ClassStmt
    ;

varDecl locals[boolean isArray=false]
    : type name=ID  ('[' ']'{$isArray=true;})? ('=' expr)? ';'
    ;

methodDecl locals[boolean isPublic=false]
    : (PUBLIC {$isPublic=true;})?
        returnType=type name=ID '(' (param (',' param)*)? ')' '{' varDecl* stmt* returnStmt '}'  #RegularMethod
    | (PUBLIC {$isPublic=true;})?
        'static' returnType=type name='main' '(' 'String' '[' ']' args=ID ')' '{' varDecl* stmt* '}' #MainMethod
    ;


type locals[boolean isArray=false]
    : valueType='int' op+='[' op+=']' {$isArray=true;} #ArrayType
    | valueType='boolean' #BooleanType
    | valueType='int' #IntType
    | valueType='String' #StringType
    | valueType='void' #VoidType
    | valueType=ID #ObjectType
    ;


stmt
    : '{' (stmt)* '}' #Brackets
    | ifExpr (elseifExpr)* (elseExpr)? #IfStmt
    | 'for' '(' stmt expr ';' expr ')' stmt #ForStmt
    | 'while' '(' expr ')' stmt #WhileStmt
    | expr ';' #ExprStmt
    | name=ID '=' expr ';' #AssignStmt
    | name=ID '[' expr ']' '=' expr ';' #ArrayAssign
    | expr '[' expr ']' '=' value=expr ';' #ArrayIndexStatement
    ;

expr
    : '[' (info+=expr (',' info+=expr)*)? ']' #ArrayInit
    |'(' expr ')' #Parentesis
    | expr '[' expr ']' #ArraySubscript
    | 'new' 'int' '[' expr ']' #ArrayDeclaration
    | 'new' className=ID '(' (expr (',' expr)*)? ')' #NewClass
    | importID=ID '.' methodName=ID '(' (expr (',' expr)*)? ')' #ImportedMethodCall
    | expr '.' methodName=ID '(' (expr (',' expr)*)? ')' #FunctionCall
    | expr '.' 'length' #Length
    | 'this' #Object
    | '!' expr #Negation
    | expr op=('*' | '/') expr #BinaryOp
    | expr op=('+' | '-') expr #BinaryOp
    | expr op=('<' | '>') expr #BinaryOp
    | expr op=('<=' | '>=' | '==' | '!=') expr #BinaryOp
    | expr op='&&' expr #BinaryOp
    | expr op='||' expr #BinaryOp
    | INTEGER #Integer
    | 'true' #BooleanId
    | 'false' #BooleanId
    | name=ID #VarRefExpr
    | ID op=('++' | '--') #Increment
    ;



